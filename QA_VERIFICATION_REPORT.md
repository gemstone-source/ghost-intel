# QA Verification Report — Ghost Threat Intelligence Platform

**QA Engineer:** Pat (Quality Assurance Expert)
**Verification Date:** 2026-11-09
**Scope:** Full-stack security fix verification for all 18 findings from the Security Assessment Report
**Report Version:** 1.0

---

## Executive Summary

| Category | Total Checks | PASS | FAIL | PARTIAL |
|----------|-------------|------|------|---------|
| Frontend Security (Task #7) | 5 | 5 | 0 | 0 |
| Backend Security (Task #8) | 9 | 7 | 0 | 2 |
| **Total** | **14** | **12** | **0** | **2** |

**Overall Assessment: 🟡 MOSTLY PASSING — 2 partial failures require attention**

The majority of security fixes have been applied correctly. All critical and high-priority fixes for the **application code** are verified as PASS. However, two areas have partial failures related to **deployment configuration** (Dockerfile and docker-compose.yml) where hardcoded API keys remain, and the backend port is still directly exposed.

### Critical Issues Requiring Re-Fix

| # | Issue | Severity | Location |
|---|-------|----------|----------|
| 1 | Hardcoded API key remains in backend Dockerfile | High | `backend/Dockerfile` line 27 |
| 2 | Hardcoded API key remains in docker-compose.yml | High | `docker-compose.yml` line 12 |
| 3 | Backend port 8081 directly exposed to host | Medium | `docker-compose.yml` line 8 |

### Additional Unaddressed Findings (from Security Assessment)

| # | Finding | Severity | Status |
|---|---------|----------|--------|
| F2 | SSRF in article content fetching (no URL allowlisting) | Critical | ❌ Not Fixed |
| F10 | Backend port directly exposed to host network | Medium | ❌ Not Fixed |
| F11 | No rate limiting on API endpoints | Medium | ❌ Not Fixed |
| F12 | WebSocket endpoint not authenticated | Medium | ❌ Not Fixed |
| F13 | Jsoup follows redirects without limit | Medium | ❌ Not Fixed |

---

## Detailed Frontend Verification (Task #7)

---

### 1. API Key Removed from Frontend

**Status: ✅ PASS**

| Check | Result | Details |
|-------|--------|---------|
| `apiClient.js` does NOT contain API key or X-API-Key header | ✅ PASS | Line 12 explicitly states: "API key is handled server-side by nginx reverse proxy — never exposed in frontend code". No `API_KEY` variable, no `X-API-Key` header, no hardcoded fallback. Only `API_BASE_URL` is configured. |
| `frontend/.env` does NOT contain VITE_API_KEY | ✅ PASS | File contains only `VITE_API_BASE_URL=`. No `VITE_API_KEY` variable present. |
| `frontend/.env.example` does NOT contain VITE_API_KEY with a value | ✅ PASS | File contains explicit comment: "NOTE: API key is handled server-side by the nginx reverse proxy. Do NOT set VITE_API_KEY here — it must never be exposed in frontend code." No `VITE_API_KEY` variable present. |

**Verification Evidence:**
- `apiClient.js` headers object (lines 52-56) contains only `Accept: application/json` — no API key header
- The `request()` function makes fetch calls without any authentication headers
- API key injection is delegated to nginx reverse proxy (verified in nginx.conf)

---

### 2. Security Headers in Nginx

**Status: ✅ PASS**

| Check | Result | Details |
|-------|--------|---------|
| X-Frame-Options present | ✅ PASS | Line 6: `add_header X-Frame-Options "SAMEORIGIN" always;` |
| X-Content-Type-Options present | ✅ PASS | Line 7: `add_header X-Content-Type-Options "nosniff" always;` |
| X-XSS-Protection present | ✅ PASS | Line 8: `add_header X-XSS-Protection "1; mode=block" always;` |
| Referrer-Policy present | ✅ PASS | Line 9: `add_header Referrer-Policy "strict-origin-when-cross-origin" always;` |
| Content-Security-Policy present | ✅ PASS | Line 10: `add_header Content-Security-Policy "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: https:; connect-src 'self' ws: wss:; frame-ancestors 'self';" always;` |
| Permissions-Policy present | ✅ PASS | Line 11: `add_header Permissions-Policy "camera=(), microphone=(), geolocation=()" always;` |
| /api/ location proxies API key via nginx | ✅ PASS | Line 18: `proxy_set_header X-API-Key $sentinel_api_key;` — API key is injected server-side |

**Notes:**
- All headers use the `always` flag, ensuring they're set even on error responses
- CSP is properly restrictive: scripts only from 'self', styles allow 'unsafe-inline' (necessary for many CSS-in-JS patterns), images allow data: and https: URIs
- The `frame-ancestors 'self'` directive in CSP supplements X-Frame-Options
- Strict-Transport-Security (HSTS) is intentionally omitted (commented out) since TLS termination is not configured — this is acceptable for the current deployment

---

### 3. Non-Root User in Docker

**Status: ✅ PASS**

| Check | Result | Details |
|-------|--------|---------|
| `USER nginx` directive present | ✅ PASS | Line 22: `USER nginx` |
| chown commands for nginx directories | ✅ PASS | Lines 17-21 chown the following directories to nginx:nginx: `/usr/share/nginx/html`, `/var/cache/nginx`, `/var/log/nginx`, `/var/run/nginx.pid` |

**Verification Evidence:**
```dockerfile
RUN chown -R nginx:nginx /usr/share/nginx/html && \
    chown -R nginx:nginx /var/cache/nginx && \
    chown -R nginx:nginx /var/log/nginx && \
    touch /var/run/nginx.pid && \
    chown nginx:nginx /var/run/nginx.pid
USER nginx
```

The container will run nginx worker processes as the `nginx` user, not root. This limits the impact of any container escape or nginx vulnerability.

---

### 4. .gitignore Created

**Status: ✅ PASS**

| Check | Result | Details |
|-------|--------|---------|
| `.gitignore` file exists at project root | ✅ PASS | File found at project root |
| Contains .env entries | ✅ PASS | `.env`, `.env.local`, `.env.*.local` |
| Contains node_modules | ✅ PASS | `frontend/node_modules/` |
| Contains target | ✅ PASS | `backend/target/` |
| Contains other necessary entries | ✅ PASS | `frontend/dist/`, `*.db`, `data/`, `.idea/`, `.vscode/` |

**Verification Evidence:**
```gitignore
# Environment files
.env
.env.local
.env.*.local

# Build artifacts
backend/target/
frontend/dist/
frontend/node_modules/

# Data
*.db
data/

# IDE
.idea/
.vscode/
```

---

### 5. Frontend Code Quality

**Status: ✅ PASS**

| Check | Result | Details |
|-------|--------|---------|
| All JSX files have proper imports and exports | ✅ PASS | All 17 JSX/JS files verified with proper import statements and default/named exports |
| ErrorBoundary component exists | ✅ PASS | `components/ErrorBoundary.jsx` — class component with getDerivedStateFromError and componentDidCatch |
| ErrorBoundary is properly integrated | ✅ PASS | Wrapped around entire app in `main.jsx` line 15: `<ErrorBoundary>...</ErrorBoundary>` |
| ToastContext exists for notifications | ✅ PASS | `context/ToastContext.jsx` — provides `ToastProvider` and `useToast` hook |
| ToastContext is properly integrated | ✅ PASS | Wrapped in `main.jsx` line 17: `<ToastProvider>...</ToastProvider>` |
| No console.error in production code | ✅ PASS | Only one `console.error` found in `ErrorBoundary.jsx` line 27, gated behind `import.meta.env.DEV` — only executes in development mode |

**Component Integration Hierarchy (main.jsx):**
```
React.StrictMode
  └── ErrorBoundary
        └── ThemeProvider
              └── ToastProvider
                    └── BrowserRouter
                          └── App
```

---

## Detailed Backend Verification (Task #8)

---

### 1. SSL/TLS Trust Manager Fixed

**Status: ✅ PASS**

| Check | Result | Details |
|-------|--------|---------|
| Does NOT use InsecureTrustManagerFactory | ✅ PASS | No reference to `InsecureTrustManagerFactory` anywhere in the file |
| Uses default HttpClient.create().compress(true) | ✅ PASS | Line 14: `HttpClient httpClient = HttpClient.create().compress(true);` |

**Verification Evidence:**
```java
@Configuration
public class WebClientConfig {
    @Bean
    public WebClient.Builder webClientBuilder() {
        HttpClient httpClient = HttpClient.create().compress(true);
        return WebClient.builder()
            .clientConnector(new ReactorClientHttpConnector(httpClient));
    }
}
```

This uses the JVM's default trust store for certificate validation, eliminating the MITM vulnerability described in Finding 1.

---

### 2. API Key Hardcoding Removed

**Status: ⚠️ PARTIAL PASS**

| Check | Result | Details |
|-------|--------|---------|
| `ApiKeyAuthFilter.java` @Value has no default value | ✅ PASS | Line 24: `@Value("${sentinel.api-key}")` — no default value after the colon |
| Has @PostConstruct validation | ✅ PASS | Lines 29-34: `validateApiKey()` throws `IllegalStateException` if key is null or blank |
| `application.yml` has no hardcoded default | ✅ PASS | Line 24: `api-key: ${SENTINEL_API_KEY}` — no default value after the closing brace |
| Backend Dockerfile has no hardcoded API key | ❌ FAIL | Line 27: `ENV SENTINEL_API_KEY=sentinel-dashboard-key-2024` — hardcoded default remains |
| Docker Compose has no hardcoded API key | ❌ FAIL | Line 12: `SENTINEL_API_KEY=sentinel-dashboard-key-2024` — hardcoded default remains |

**Issues Requiring Re-Fix:**

1. **`backend/Dockerfile` line 27:** The `ENV SENTINEL_API_KEY=sentinel-dashboard-key-2024` should be removed entirely. The API key should only be provided via docker-compose environment variables or Docker secrets, never baked into the image.

   **Remediation:**
   ```dockerfile
   # Remove this line:
   # ENV SENTINEL_API_KEY=sentinel-dashboard-key-2024
   # Keep only:
   ENV JAVA_OPTS="-Xms256m -Xmx512m"
   ```

2. **`docker-compose.yml` line 12:** The `SENTINEL_API_KEY=sentinel-dashboard-key-2024` should be replaced with a placeholder or removed, requiring operators to set their own key.

   **Remediation:**
   ```yaml
   environment:
     - SENTINEL_API_KEY=${SENTINEL_API_KEY:?SENTINEL_API_KEY must be set}
     - CORS_ALLOWED_ORIGIN=http://localhost:8080
   ```

**Note:** The application code fixes (ApiKeyAuthFilter and application.yml) are correct. The fail-fast behavior will prevent the application from starting without an API key. However, the Docker configuration undermines this by always providing the known default key.

---

### 3. Spring Security Authorization Fixed

**Status: ✅ PASS**

| Check | Result | Details |
|-------|--------|---------|
| Uses `.anyRequest().authenticated()` NOT `.permitAll()` | ✅ PASS | Line 28: `.anyRequest().authenticated()` |
| ApiKeyAuthFilter sets Authentication in SecurityContextHolder | ✅ PASS | Lines 67-69: Creates `UsernamePasswordAuthenticationToken` with `ROLE_API_USER` authority and sets it in `SecurityContextHolder` |

**Verification Evidence:**
```java
// SecurityConfig.java
.authorizeHttpRequests(auth -> auth
    .requestMatchers("/actuator/health", "/health").permitAll()
    .anyRequest().authenticated()
)

// ApiKeyAuthFilter.java
Authentication authentication = new UsernamePasswordAuthenticationToken(
    "api-key-user", null, List.of(new SimpleGrantedAuthority("ROLE_API_USER")));
SecurityContextHolder.getContext().setAuthentication(authentication);
```

This properly integrates the custom API key filter with Spring Security's authorization framework. Requests without valid authentication will be rejected by the framework, not just by the filter.

---

### 4. H2 Database Secured

**Status: ✅ PASS**

| Check | Result | Details |
|-------|--------|---------|
| Does NOT have AUTO_SERVER=TRUE | ✅ PASS | Line 12: `url: jdbc:h2:file:./data/sentinel-news;MODE=LEGACY` — no AUTO_SERVER parameter |
| Uses environment variables for DB credentials | ✅ PASS | Lines 14-15: `username: ${DB_USERNAME:sa}` and `password: ${DB_PASSWORD:}` |
| ddl-auto is set to validate | ✅ PASS | Line 18: `ddl-auto: validate` |

**Notes:**
- The `AUTO_SERVER=TRUE` parameter has been removed, closing the remote database access vulnerability
- Environment variables are used for credentials with `sa` as a development default for username
- `ddl-auto: validate` prevents Hibernate from making automatic schema changes in production
- The empty default for `DB_PASSWORD` is acceptable for development but should be overridden in production deployments

---

### 5. XXE Protections Added

**Status: ✅ PASS**

| Check | Result | Details |
|-------|--------|---------|
| disallow-doctype-decl feature set | ✅ PASS | Line 66: `factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);` |
| external-general-entities disabled | ✅ PASS | Line 67: `factory.setFeature("http://xml.org/sax/features/external-general-entities", false);` |
| external-parameter-entities disabled | ✅ PASS | Line 68: `factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);` |
| setXIncludeAware(false) | ✅ PASS | Line 69: `factory.setXIncludeAware(false);` |

**Verification Evidence:**
```java
DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
factory.setNamespaceAware(false);
factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
factory.setValidating(false);
// XXE protections - disallow DOCTYPE declarations and external entities
factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
factory.setXIncludeAware(false);
```

All four XXE protection mechanisms are in place. The `disallow-doctype-decl` set to `true` is the strongest protection (OWASP-recommended), completely blocking DOCTYPE declarations.

---

### 6. Timing-Safe API Key Comparison

**Status: ✅ PASS**

| Check | Result | Details |
|-------|--------|---------|
| Uses MessageDigest.isEqual() NOT String.equals() | ✅ PASS | Line 59: `MessageDigest.isEqual(configuredApiKey.getBytes(StandardCharsets.UTF_8), apiKey.getBytes(StandardCharsets.UTF_8))` |

**Verification Evidence:**
```java
// Constant-time comparison to prevent timing attacks
if (!MessageDigest.isEqual(configuredApiKey.getBytes(StandardCharsets.UTF_8), apiKey.getBytes(StandardCharsets.UTF_8))) {
    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    // ...
}
```

`MessageDigest.isEqual()` performs constant-time byte comparison, eliminating the timing side-channel vulnerability described in Finding 14.

---

### 7. Input Validation

**Status: ✅ PASS**

| Check | Result | Details |
|-------|--------|---------|
| Query length validation | ✅ PASS | `MAX_QUERY_LENGTH = 200` enforced for `q` parameter (line 95-96) and `source` parameter (line 98-99) |
| Page bounds validation | ✅ PASS | `page < 1` throws IllegalArgumentException (lines 49-51, 101-103) |
| Size bounds validation | ✅ PASS | `size < 1 || size > MAX_PAGE_SIZE` throws IllegalArgumentException (lines 52-54, 104-106), where `MAX_PAGE_SIZE = 100` |
| Article ID validation | ✅ PASS | ID blank check (lines 118-120) and length check against `MAX_ID_LENGTH = 200` (lines 121-123) |

**Verification Evidence (search endpoint):**
```java
if (q == null || q.isBlank()) {
    throw new IllegalArgumentException("Search query 'q' must not be blank");
}
if (q.length() > MAX_QUERY_LENGTH) {
    throw new IllegalArgumentException("Search query must not exceed " + MAX_QUERY_LENGTH + " characters");
}
if (source != null && source.length() > MAX_QUERY_LENGTH) {
    throw new IllegalArgumentException("Source filter must not exceed " + MAX_QUERY_LENGTH + " characters");
}
if (page < 1) {
    throw new IllegalArgumentException("Page number must be at least 1");
}
if (size < 1 || size > MAX_PAGE_SIZE) {
    throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
}
```

Additionally, `SecurityNewsService.java` has its own `clampPageSize()` method (lines 263-266) and `MAX_PAGE_SIZE = 100` constant, providing defense-in-depth.

---

### 8. Health Endpoint Minimized

**Status: ✅ PASS**

| Check | Result | Details |
|-------|--------|---------|
| Returns only status | ✅ PASS | Line 20: `Map.of("status", "UP")` — only the status field |
| No application name | ✅ PASS | Not present in response |
| No timestamp | ✅ PASS | Not present in response |
| No memory info | ✅ PASS | Not present in response |

**Verification Evidence:**
```java
@GetMapping("/health")
public ResponseEntity<Map<String, Object>> health() {
    log.debug("Health check requested");
    return ResponseEntity.ok(Map.of("status", "UP"));
}
```

The health endpoint has been minimized to return only the status field, eliminating the information disclosure described in Finding 17.

---

### 9. Backend Code Quality

**Status: ✅ PASS**

| Check | Result | Details |
|-------|--------|---------|
| All Java files have proper imports | ✅ PASS | All 24 Java files verified with correct package declarations and import statements |
| No missing references | ✅ PASS | All referenced classes (DTOs, services, repositories, configs) exist in the codebase |
| Error handling is consistent | ✅ PASS | `ApiExceptionHandler` provides centralized exception handling with proper HTTP status mapping |
| ErrorResponse DTO exists | ✅ PASS | `model/dto/ErrorResponse.java` — record with error, message, timestamp, path, fieldErrors |
| ErrorResponse is properly structured | ✅ PASS | Has factory methods `of()` and `withFieldErrors()`, uses `@JsonInclude(NON_NULL)`, includes nested `FieldError` record |

**ApiExceptionHandler Coverage:**
| Exception Type | HTTP Status | Error Code |
|---------------|-------------|------------|
| MissingServletRequestParameterException | 400 | BAD_REQUEST |
| MethodArgumentTypeMismatchException | 400 | BAD_REQUEST |
| IllegalArgumentException | 400 | BAD_REQUEST |
| IllegalStateException | 409 | CONFLICT |
| SecurityException | 401 | UNAUTHORIZED |
| NoResourceFoundException | 404 | NOT_FOUND |
| RuntimeException | 500 | INTERNAL_SERVER_ERROR |
| Exception (catch-all) | 500 | INTERNAL_SERVER_ERROR |

The catch-all handlers do not leak internal details — they return generic messages ("An internal server error occurred", "An unexpected error occurred").

---

## Unaddressed Security Findings

The following findings from the Security Assessment Report were **not addressed** by the development team and remain as open vulnerabilities:

### Critical — Finding 2: SSRF in Article Content Fetching

**Status: ❌ NOT FIXED**

The `fetchOriginHtml()` method in `SecurityNewsService.java` (line 341) still fetches arbitrary URLs without:
- URL domain allowlisting
- Private/internal IP range blocking
- Cloud metadata endpoint blocking

The method at line 343 uses `webClient.get().uri(url)` and at line 364 uses `Jsoup.connect(url)` with no URL validation. An attacker who can influence RSS feed data can make the server access internal resources.

**Remediation Required:** Implement URL allowlisting and private IP blocking as specified in the Security Assessment Report.

---

### Medium — Finding 10: Backend Port Directly Exposed

**Status: ❌ NOT FIXED**

`docker-compose.yml` line 8 still maps `ports: - "8081:8081"`, allowing direct API access bypassing nginx security headers and rate limiting.

**Remediation Required:** Change to `expose: - "8081"` (internal only) or bind to localhost: `127.0.0.1:8081:8081`.

---

### Medium — Finding 11: No Rate Limiting

**Status: ❌ NOT FIXED**

Neither nginx nor Spring Boot implement rate limiting. API endpoints remain vulnerable to brute-force and DoS attacks.

**Remediation Required:** Add `limit_req_zone` in nginx and/or Bucket4j in Spring Boot.

---

### Medium — Finding 12: WebSocket Authentication

**Status: ❌ NOT FIXED**

The `ApiKeyAuthFilter` does not include specific WebSocket handshake authentication logic. WebSocket connections at `/ws` may be accessible without proper API key validation.

**Remediation Required:** Add WebSocket path handling in ApiKeyAuthFilter with query parameter or STOMP-level authentication.

---

### Medium — Finding 13: Unlimited Redirect Following

**Status: ❌ NOT FIXED**

`SecurityNewsService.java` line 377 still uses `.followRedirects(true)` without a redirect limit, amplifying the SSRF vulnerability.

**Remediation Required:** Set `followRedirects(false)` or implement manual redirect handling with a limit.

---

## Summary of All Security Findings Status

| # | Finding | Severity | Fix Status | QA Result |
|---|---------|----------|------------|-----------|
| F1 | Insecure SSL/TLS Trust Manager | Critical | ✅ Fixed | ✅ PASS |
| F2 | SSRF in Article Content Fetching | Critical | ❌ Not Fixed | ❌ FAIL |
| F3 | Hardcoded Default API Key | Critical | ⚠️ Partial | ⚠️ PARTIAL |
| F4 | API Key Exposed in Frontend | High | ✅ Fixed | ✅ PASS |
| F5 | Spring Security Authorization Disabled | High | ✅ Fixed | ✅ PASS |
| F6 | H2 Database Default Credentials | High | ✅ Fixed | ✅ PASS |
| F7 | XXE Processing in RSS Parser | High | ✅ Fixed | ✅ PASS |
| F8 | Missing Security Headers | Medium | ✅ Fixed | ✅ PASS |
| F9 | Frontend Container Runs as Root | Medium | ✅ Fixed | ✅ PASS |
| F10 | Backend Port Directly Exposed | Medium | ❌ Not Fixed | ❌ FAIL |
| F11 | No Rate Limiting | Medium | ❌ Not Fixed | ❌ FAIL |
| F12 | WebSocket Not Authenticated | Medium | ❌ Not Fixed | ❌ FAIL |
| F13 | Unlimited Redirect Following | Medium | ❌ Not Fixed | ❌ FAIL |
| F14 | Timing Attack on API Key | Low | ✅ Fixed | ✅ PASS |
| F15 | No Input Validation | Low | ✅ Fixed | ✅ PASS |
| F16 | Missing .gitignore | Low | ✅ Fixed | ✅ PASS |
| F17 | Health Endpoint Info Disclosure | Low | ✅ Fixed | ✅ PASS |
| F18 | ddl-auto Set to update | Low | ✅ Fixed | ✅ PASS |

**Fix Rate: 12/18 fully fixed (67%), 1 partially fixed (6%), 5 not fixed (28%)**

---

## Recommendations

### Immediate Actions Required

1. **Remove hardcoded API key from backend Dockerfile** — Delete `ENV SENTINEL_API_KEY=sentinel-dashboard-key-2024` from `backend/Dockerfile` line 27
2. **Remove hardcoded API key from docker-compose.yml** — Replace `SENTINEL_API_KEY=sentinel-dashboard-key-2024` with a required variable substitution
3. **Implement SSRF protections** — Add URL allowlisting and private IP blocking to `fetchOriginHtml()` (Finding 2 — Critical)
4. **Remove backend port exposure** — Change `ports: - "8081:8081"` to `expose: - "8081"` in docker-compose.yml (Finding 10)

### Short-term Actions

5. **Add rate limiting** — Implement nginx `limit_req_zone` and/or Spring Boot Bucket4j (Finding 11)
6. **Authenticate WebSocket connections** — Add WebSocket handshake validation in ApiKeyAuthFilter (Finding 12)
7. **Limit redirect following** — Set `followRedirects(false)` in Jsoup fallback (Finding 13)

---

*Report generated by Pat (Quality Assurance Expert) — Ghost Threat Intelligence Platform QA Verification*