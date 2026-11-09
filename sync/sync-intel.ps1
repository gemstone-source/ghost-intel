<#
.SYNOPSIS
    sync-intel.ps1 - OpenCTI -> Wazuh CDB list synchronizer

.DESCRIPTION
    Pulls malicious IPv4 addresses and file hashes from OpenCTI via the GraphQL
    API, writes them to Wazuh Constant Database (CDB) lookup lists in
    key:value format with strict LF (\n) line endings (CRLF stripped), then
    programmatically reloads the Wazuh manager so the new IOCs are enforced
    by custom rules 110101 / 110102.

    Can run natively on the Windows host (Task Scheduler) or inside an
    Alpine-based cron sync container that has the wazuh-docker config volume
    mounted.

.PARAMETER OpenCtiUrl
    Base URL of the OpenCTI platform (e.g. http://localhost:8080).

.PARAMETER OpenCtiToken
    OpenCTI API token (bearer). Defaults to env:OPENCTI_TOKEN.

.PARAMETER WazuhContainer
    Name of the Wazuh manager container as seen by `docker ps`.
    In the wazuh-docker single-node stack this is `wazuh.manager`.

.PARAMETER CdbIpListPath
    Host path to the opencti-ips CDB list (mounted into the manager).

.PARAMETER CdbHashListPath
    Host path to the opencti-hashes CDB list (mounted into the manager).

.PARAMETER ScoreThreshold
    Minimum x_opencti_score for an observable to be considered malicious.

.EXAMPLE
    .\sync-intel.ps1 -OpenCtiUrl http://localhost:8080 `
        -OpenCtiToken $env:OPENCTI_TOKEN
#>

[CmdletBinding()]
param(
    [string]$OpenCtiUrl      = $env:OPENCTI_URL,
    [string]$OpenCtiToken    = $env:OPENCTI_TOKEN,
    [string]$WazuhContainer  = "wazuh.manager",
    [string]$CdbIpListPath   = "C:\wazuh-docker\single-node\config\wazuh_cluster\etc\lists\opencti-ips",
    [string]$CdbHashListPath = "C:\wazuh-docker\single-node\config\wazuh_cluster\etc\lists\opencti-hashes",
    [int]   $MaxResults      = 5000,
    [int]   $ScoreThreshold  = 50,
    [int]   $MaxTotal        = 100000,
    [switch]$SkipReload
)

$ErrorActionPreference = "Stop"

# ---------------------------------------------------------------------------
# GraphQL helper
# ---------------------------------------------------------------------------
function Invoke-OpenCtiGraphQL {
    param(
        [Parameter(Mandatory)] [string]$Query,
        [hashtable]$Variables = @{}
    )
    if ([string]::IsNullOrWhiteSpace($OpenCtiUrl)) {
        throw "OpenCtiUrl is not set. Pass -OpenCtiUrl or set env:OPENCTI_URL."
    }
    if ([string]::IsNullOrWhiteSpace($OpenCtiToken)) {
        throw "OpenCtiToken is not set. Pass -OpenCtiToken or set env:OPENCTI_TOKEN."
    }

    $payload = @{ query = $Query; variables = $Variables } | ConvertTo-Json -Depth 10 -Compress
    $headers = @{
        "Authorization" = "Bearer $OpenCtiToken"
        "Content-Type"  = "application/json"
    }

    try {
        $resp = Invoke-RestMethod -Method Post -Uri "$OpenCtiUrl/graphql" `
            -Headers $headers -Body $payload -TimeoutSec 60
    } catch {
        throw "OpenCTI GraphQL request failed: $($_.Exception.Message)"
    }

    if ($resp.errors) {
        throw "OpenCTI GraphQL returned errors: $($resp.errors | ConvertTo-Json -Depth 5)"
    }
    return $resp.data
}

# ---------------------------------------------------------------------------
# GraphQL queries (paginated, score-filtered malicious observables)
# ---------------------------------------------------------------------------
$ipQuery = @"
query(`$cursor: ID, `$limit: Int) {
  stixCyberObservables(
    first: `$limit
    after: `$cursor
    filters: [
      { key: "entity_type",   values: ["IPv4-Addr"] }
      { key: "x_opencti_score", values: ["$ScoreThreshold"], operator: "gt" }
    ]
    orderBy: created_at
    orderMode: desc
  ) {
    edges { node { observable_value x_opencti_score } }
    pageInfo { endCursor hasNextPage }
  }
}
"@

$hashQuery = @"
query(`$cursor: ID, `$limit: Int) {
  stixCyberObservables(
    first: `$limit
    after: `$cursor
    filters: [
      { key: "entity_type",   values: ["File"] }
      { key: "x_opencti_score", values: ["$ScoreThreshold"], operator: "gt" }
    ]
    orderBy: created_at
    orderMode: desc
  ) {
    edges { node { observable_value x_opencti_score } }
    pageInfo { endCursor hasNextPage }
  }
}
"@

# ---------------------------------------------------------------------------
# Paginated fetch with deduplication
# ---------------------------------------------------------------------------
function Get-AllObservables {
    param([Parameter(Mandatory)] [string]$Query, [string]$Label)

    $set = [System.Collections.Generic.HashSet[string]]::new(
        [System.StringComparer]::OrdinalIgnoreCase)
    $cursor = $null
    $page = 0

    do {
        $data = Invoke-OpenCtiGraphQL -Query $Query -Variables @{ limit = $MaxResults; cursor = $cursor }
        $obs  = $data.stixCyberObservables
        $page++

        foreach ($edge in $obs.edges) {
            $v = $edge.node.observable_value
            if (-not [string]::IsNullOrWhiteSpace($v)) { [void]$set.Add($v.Trim()) }
        }

        $cursor = $obs.pageInfo.endCursor
        $more   = $obs.pageInfo.hasNextPage
        Write-Verbose "[$Label] page $page -> running total $($set.Count)"
    } while ($more -and $set.Count -lt $MaxTotal)

    Write-Host "[$Label] retrieved $($set.Count) unique observables"
    return $set
}

# ---------------------------------------------------------------------------
# Normalize file hashes
#   OpenCTI File observable_value may be "SHA-256:abcd..." or a bare hash.
#   We extract any 32/40/64 hex string (MD5/SHA1/SHA256) and lowercase it.
# ---------------------------------------------------------------------------
function Normalize-Hashes {
    param([System.Collections.Generic.IEnumerable[string]]$Raw)

    $out = [System.Collections.Generic.HashSet[string]]::new(
        [System.StringComparer]::OrdinalIgnoreCase)
    $rx  = [regex]::new('(?i)\b[a-f0-9]{32}\b|\b[a-f0-9]{40}\b|\b[a-f0-9]{64}\b')

    foreach ($v in $Raw) {
        if ([string]::IsNullOrWhiteSpace($v)) { continue }
        $m = $rx.Matches($v)
        if ($m.Count -gt 0) {
            foreach ($match in $m) { [void]$out.Add($match.Value.ToLowerInvariant()) }
        } else {
            [void]$out.Add($v.Trim().ToLowerInvariant())
        }
    }
    return $out
}

# ---------------------------------------------------------------------------
# Write CDB list with guaranteed LF line endings (no CR)
# ---------------------------------------------------------------------------
function Write-CdbList {
    param(
        [Parameter(Mandatory)] [string]$Path,
        [Parameter(Mandatory)] [System.Collections.Generic.IEnumerable[string]]$Keys,
        [Parameter(Mandatory)] [string]$ValueLabel
    )

    $dir = Split-Path -Parent $Path
    if (-not (Test-Path $dir)) { New-Item -ItemType Directory -Path $dir -Force | Out-Null }

    $sb = [System.Text.StringBuilder]::new()
    foreach ($k in ($Keys | Sort-Object -Unique)) {
        if ([string]::IsNullOrWhiteSpace($k)) { continue }
        [void]$sb.Append($k).Append(':').Append($ValueLabel).Append("`n")
    }
    $content = $sb.ToString()

    # Belt-and-suspenders: strip every CR regardless of source
    $content = $content -replace "`r`n", "`n"
    $content = $content -replace "`r",   "`n"

    # Write UTF-8 without BOM (Wazuh CDB parser is byte-oriented)
    [System.IO.File]::WriteAllText($Path, $content, [System.Text.UTF8Encoding]::new($false))

    $lineCount = ($content -split "`n" | Where-Object { $_ -ne '' }).Count
    Write-Host "Wrote $Path ($lineCount keys, LF endings, no BOM)"
}

# ===========================================================================
# Main
# ===========================================================================
Write-Host "=== OpenCTI -> Wazuh CDB sync started $(Get-Date -Format o) ==="

$ips   = Get-AllObservables -Query $ipQuery   -Label "IPv4"
$rawH  = Get-AllObservables -Query $hashQuery -Label "File"
$hashes = Normalize-Hashes -Raw $rawH
Write-Host "[Hash] normalized to $($hashes.Count) unique hashes"

Write-CdbList -Path $CdbIpListPath   -Keys $ips    -ValueLabel "opencti_malicious_ip"
Write-CdbList -Path $CdbHashListPath -Keys $hashes -ValueLabel "opencti_malicious_hash"

if ($SkipReload) {
    Write-Host "Skipping Wazuh reload (-SkipReload specified)."
    return
}

# Reload Wazuh manager so CDB lists are re-parsed into memory.
# Using -i (non-interactive) for cron/Task Scheduler safety; -t would fail
# without a TTY. Container name `wazuh.manager` matches wazuh-docker single-node.
Write-Host "Reloading Wazuh manager (container: $WazuhContainer)..."
try {
    & docker exec -i $WazuhContainer /var/ossec/bin/wazuh-control reload
    Write-Host "Wazuh manager reloaded successfully."
} catch {
    Write-Error "Wazuh reload failed: $($_.Exception.Message)"
    exit 1
}

Write-Host "=== Sync complete $(Get-Date -Format o) ==="