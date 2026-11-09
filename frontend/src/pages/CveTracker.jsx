import { useState, useEffect, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import apiClient from '../services/apiClient';
import LoadingSpinner from '../components/LoadingSpinner';

const SEVERITY_COLORS = {
  CRITICAL: '#ff0033',
  HIGH: '#ff8800',
  MEDIUM: '#ffdd00',
  LOW: '#44aaff',
};

const SEVERITY_BG = {
  CRITICAL: 'rgba(255,0,51,0.15)',
  HIGH: 'rgba(255,136,0,0.15)',
  MEDIUM: 'rgba(255,221,0,0.15)',
  LOW: 'rgba(68,170,255,0.15)',
};

const SORT_OPTIONS = [
  { value: 'cvss', label: 'CVSS ↓' },
  { value: 'epss', label: 'EPSS ↓' },
  { value: 'kev', label: 'KEV first' },
  { value: 'firstSeen', label: 'First seen ↓' },
  { value: 'id', label: 'CVE ID A→Z' },
];

function CveTracker() {
  const navigate = useNavigate();
  const [cves, setCves] = useState([]);
  const [totalCount, setTotalCount] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [severity, setSeverity] = useState('');
  const [kevOnly, setKevOnly] = useState(false);
  const [hasPocOnly, setHasPocOnly] = useState(false);
  const [sort, setSort] = useState('cvss');
  const [page, setPage] = useState(1);
  const [enriching, setEnriching] = useState(false);
  const [cveRelevance, setCveRelevance] = useState({});
  const [relevantOnly, setRelevantOnly] = useState(false);
  const pageSize = 25;

  const fetchCves = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);
      const params = { page, size: pageSize, sort };
      if (severity) params.severity = severity;
      if (kevOnly) params.kevOnly = true;
      if (hasPocOnly) params.hasPocOnly = true;
      const { data } = await apiClient.get('/api/cves', params);
      setCves(data.items || []);
      setTotalCount(data.totalCount || 0);
      const items = data.items || [];
      if (items.length > 0) {
        try {
          const ids = items.map((c) => c.id).join(',');
          const { data: rel } = await apiClient.get('/api/watchlist/match-cves', { ids });
          setCveRelevance(rel || {});
        } catch {
          setCveRelevance({});
        }
      }
    } catch (err) {
      setError(err.message || 'Failed to fetch CVEs');
    } finally {
      setLoading(false);
    }
  }, [page, severity, kevOnly, hasPocOnly, sort]);

  useEffect(() => { fetchCves(); }, [fetchCves]);

  const handleEnrich = async () => {
    try {
      setEnriching(true);
      await apiClient.post('/api/cves/enrich', {}, { timeout: 120000 });
      await fetchCves();
    } catch (err) {
      setError(err.message || 'Enrichment failed');
    } finally {
      setEnriching(false);
    }
  };

  const totalPages = Math.ceil(totalCount / pageSize);

  const thStyle = {
    padding: 'var(--space-2) var(--space-3)',
    fontSize: 'var(--text-xs)',
    fontFamily: 'var(--font-mono)',
    color: 'var(--text-muted)',
    textAlign: 'left',
    borderBottom: '1px solid var(--border-primary)',
    whiteSpace: 'nowrap',
  };

  const tdStyle = {
    padding: 'var(--space-2) var(--space-3)',
    fontSize: 'var(--text-sm)',
    color: 'var(--text-primary)',
    borderBottom: '1px solid var(--border-secondary)',
  };

  return (
    <div style={{ padding: 'var(--space-6)', maxWidth: '1400px', margin: '0 auto' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 'var(--space-5)' }}>
        <div>
          <h1 style={{ fontSize: 'var(--text-2xl)', fontWeight: 700, color: 'var(--text-primary)', margin: 0 }}>
            CVE Tracker
          </h1>
          <p style={{ color: 'var(--text-secondary)', fontSize: 'var(--text-sm)', marginTop: 'var(--space-2)' }}>
            {totalCount} CVEs tracked{kevOnly && ' · KEV only'}{hasPocOnly && ' · has PoC'}
          </p>
        </div>
        <button
          onClick={handleEnrich}
          disabled={enriching}
          style={{
            padding: 'var(--space-2) var(--space-4)',
            borderRadius: 'var(--radius-md)',
            border: '1px solid var(--border-primary)',
            backgroundColor: 'var(--bg-tertiary)',
            color: 'var(--accent-cyan)',
            cursor: enriching ? 'not-allowed' : 'pointer',
            fontSize: 'var(--text-sm)',
            fontFamily: 'var(--font-mono)',
            opacity: enriching ? 0.6 : 1,
          }}
        >
          {enriching ? '↻ Enriching...' : '↻ Enrich from NVD'}
        </button>
      </div>

      <div style={{ display: 'flex', gap: 'var(--space-4)', marginBottom: 'var(--space-5)', flexWrap: 'wrap', alignItems: 'center' }}>
        <select
          value={severity}
          onChange={(e) => { setSeverity(e.target.value); setPage(1); }}
          style={{
            padding: 'var(--space-2) var(--space-3)',
            borderRadius: 'var(--radius-md)',
            border: '1px solid var(--border-primary)',
            backgroundColor: 'var(--bg-secondary)',
            color: 'var(--text-primary)',
            fontSize: 'var(--text-sm)',
            fontFamily: 'var(--font-mono)',
          }}
        >
          <option value="">All severities</option>
          <option value="CRITICAL">Critical</option>
          <option value="HIGH">High</option>
          <option value="MEDIUM">Medium</option>
          <option value="LOW">Low</option>
        </select>

        <label style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-2)', cursor: 'pointer', fontSize: 'var(--text-sm)', fontFamily: 'var(--font-mono)', color: 'var(--text-secondary)' }}>
          <input type="checkbox" checked={kevOnly} onChange={(e) => { setKevOnly(e.target.checked); setPage(1); }} />
          KEV only
        </label>

        <label style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-2)', cursor: 'pointer', fontSize: 'var(--text-sm)', fontFamily: 'var(--font-mono)', color: 'var(--text-secondary)' }}>
          <input type="checkbox" checked={hasPocOnly} onChange={(e) => { setHasPocOnly(e.target.checked); setPage(1); }} />
          Has PoC
        </label>

        <label style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-2)', cursor: 'pointer', fontSize: 'var(--text-sm)', fontFamily: 'var(--font-mono)', color: 'var(--text-secondary)' }}>
          <input type="checkbox" checked={relevantOnly} onChange={(e) => { setRelevantOnly(e.target.checked); setPage(1); }} />
          Relevant to us
        </label>

        <select
          value={sort}
          onChange={(e) => { setSort(e.target.value); setPage(1); }}
          style={{
            padding: 'var(--space-2) var(--space-3)',
            borderRadius: 'var(--radius-md)',
            border: '1px solid var(--border-primary)',
            backgroundColor: 'var(--bg-secondary)',
            color: 'var(--text-primary)',
            fontSize: 'var(--text-sm)',
            fontFamily: 'var(--font-mono)',
          }}
        >
          {SORT_OPTIONS.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
        </select>
      </div>

      {error && (
        <div style={{ padding: 'var(--space-4)', backgroundColor: 'rgba(255,107,107,0.1)', borderRadius: 'var(--radius-md)', color: '#ff6b6b', marginBottom: 'var(--space-4)' }}>
          {error}
        </div>
      )}

      {loading ? (
        <LoadingSpinner />
      ) : cves.length === 0 ? (
        <div style={{ textAlign: 'center', padding: 'var(--space-8)', color: 'var(--text-muted)' }}>
          No CVEs found. CVEs are extracted from articles automatically — try refreshing feeds.
        </div>
      ) : relevantOnly && !cves.some((c) => cveRelevance[c.id]) ? (
        <div style={{ textAlign: 'center', padding: 'var(--space-8)', color: 'var(--text-muted)' }}>
          No CVEs on this page match your watchlist. Try adding watchlist entries or checking other pages.
        </div>
      ) : (
        <div style={{ overflowX: 'auto' }}>
          <table style={{ width: '100%', borderCollapse: 'collapse' }}>
            <thead>
              <tr>
                <th style={thStyle}>CVE</th>
                <th style={thStyle}>CVSS</th>
                <th style={thStyle}>Severity</th>
                <th style={thStyle}>EPSS %</th>
                <th style={thStyle}>KEV</th>
                <th style={thStyle}>PoC</th>
                <th style={thStyle}>First seen</th>
                <th style={thStyle}>Articles</th>
              </tr>
            </thead>
            <tbody>
              {cves.filter((c) => !relevantOnly || cveRelevance[c.id]).map((cve) => {
                const sevColor = SEVERITY_COLORS[cve.cvssSeverity] || '#888';
                const sevBg = SEVERITY_BG[cve.cvssSeverity] || 'transparent';
                return (
                  <tr
                    key={cve.id}
                    role="button"
                    tabIndex={0}
                    onClick={() => navigate(`/cves/${cve.id}`)}
                    onKeyDown={(e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); navigate(`/cves/${cve.id}`); } }}
                    style={{ cursor: 'pointer', transition: 'background var(--transition-fast)' }}
                    onMouseEnter={(e) => { e.currentTarget.style.backgroundColor = 'var(--bg-hover)'; }}
                    onMouseLeave={(e) => { e.currentTarget.style.backgroundColor = 'transparent'; }}
                  >
                    <td style={{ ...tdStyle, fontFamily: 'var(--font-mono)', color: 'var(--accent-cyan)', fontWeight: 600 }}>
                      <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-2)' }}>
                        <span>{cve.id}</span>
                        {cveRelevance[cve.id] && (
                          <span
                            title={`Matches watchlist: ${cveRelevance[cve.id]}`}
                            style={{
                              padding: '1px var(--space-2)',
                              borderRadius: 'var(--radius-sm)',
                              backgroundColor: 'rgba(78,205,196,0.15)',
                              color: '#4ecdc4',
                              fontSize: '10px',
                              fontWeight: 600,
                              cursor: 'help',
                            }}
                          >
                            Relevant
                          </span>
                        )}
                      </div>
                    </td>
                    <td style={tdStyle}>
                      {cve.cvssScore != null ? cve.cvssScore.toFixed(1) : '—'}
                    </td>
                    <td style={tdStyle}>
                      {cve.cvssSeverity ? (
                        <span style={{ padding: '2px var(--space-2)', borderRadius: 'var(--radius-sm)', backgroundColor: sevBg, color: sevColor, fontSize: 'var(--text-xs)', fontFamily: 'var(--font-mono)', fontWeight: 600 }}>
                          {cve.cvssSeverity}
                        </span>
                      ) : '—'}
                    </td>
                    <td style={tdStyle} title={cve.epssScore != null ? `EPSS score: ${(cve.epssScore * 100).toFixed(2)}%` : undefined}>
                      {cve.epssPercentile != null ? `${(cve.epssPercentile * 100).toFixed(1)}%` : '—'}
                    </td>
                    <td style={tdStyle}>
                      {cve.kevFlag ? (
                        <span style={{ padding: '2px var(--space-2)', borderRadius: 'var(--radius-sm)', backgroundColor: 'rgba(255,0,51,0.15)', color: '#ff0033', fontSize: 'var(--text-xs)', fontFamily: 'var(--font-mono)', fontWeight: 700 }}>
                          KEV
                        </span>
                      ) : '—'}
                    </td>
                    <td style={tdStyle}>
                      {cve.pocCount > 0 ? (
                        <span style={{ color: 'var(--accent-cyan)', fontSize: 'var(--text-xs)', fontFamily: 'var(--font-mono)', fontWeight: 600 }}>
                          {cve.pocCount}
                        </span>
                      ) : cve.hasPoc ? (
                        <span style={{ color: 'var(--accent-cyan)', fontSize: 'var(--text-xs)' }}>✓ Yes</span>
                      ) : '—'}
                    </td>
                    <td style={{ ...tdStyle, color: 'var(--text-muted)', fontSize: 'var(--text-xs)' }}>
                      {cve.firstSeen ? new Date(cve.firstSeen).toLocaleDateString() : '—'}
                    </td>
                    <td style={tdStyle}>
                      {cve.articleCount > 0 ? cve.articleCount : '—'}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {!loading && totalPages > 1 && (
        <div style={{ display: 'flex', justifyContent: 'center', alignItems: 'center', gap: 'var(--space-3)', marginTop: 'var(--space-6)' }}>
          <button
            onClick={() => setPage(Math.max(1, page - 1))}
            disabled={page === 1}
            style={{
              padding: 'var(--space-2) var(--space-4)',
              borderRadius: 'var(--radius-md)',
              border: '1px solid var(--border-primary)',
              backgroundColor: 'var(--bg-tertiary)',
              color: page === 1 ? 'var(--text-muted)' : 'var(--text-primary)',
              cursor: page === 1 ? 'not-allowed' : 'pointer',
              fontSize: 'var(--text-sm)',
            }}
          >
            ← Prev
          </button>
          <span style={{ color: 'var(--text-secondary)', fontSize: 'var(--text-sm)', fontFamily: 'var(--font-mono)' }}>
            Page {page} of {totalPages}
          </span>
          <button
            onClick={() => setPage(Math.min(totalPages, page + 1))}
            disabled={page === totalPages}
            style={{
              padding: 'var(--space-2) var(--space-4)',
              borderRadius: 'var(--radius-md)',
              border: '1px solid var(--border-primary)',
              backgroundColor: 'var(--bg-tertiary)',
              color: page === totalPages ? 'var(--text-muted)' : 'var(--text-primary)',
              cursor: page === totalPages ? 'not-allowed' : 'pointer',
              fontSize: 'var(--text-sm)',
            }}
          >
            Next →
          </button>
        </div>
      )}
    </div>
  );
}

export default CveTracker;