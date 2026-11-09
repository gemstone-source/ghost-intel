# SENTINEL CTI Dashboard — Security Assessment Report

**Assessment Date:** 2026-11-09  
**Assessor:** Jordan (Security Researcher)  
**Scope:** Full-stack security assessment of the Ghost Threat Intelligence Platform  
**Overall Risk Rating: 🔴 CRITICAL**

---

## Executive Summary

The SENTINEL CTI Dashboard contains **multiple critical and high-severity vulnerabilities** that collectively undermine the security posture of the entire application. The most severe issues include:

- **Insecure SSL/TLS trust manager** that disables all certificate validation, enabling man-in-the-middle attacks on all outbound requests
- **Server-Side Request Forgery (SSRF)** in the article content fetching feature, allowing attackers to make the server access arbitrary internal resources
- **Hardcoded default API key** exposed in frontend code, Docker images, and configuration files — effectively making the API key public
- **Broken authorization** — Spring Security is configured to `permitAll()` on all endpoints, rendering the API key filter ineffective as an enforcement mechanism
- **Missing security headers** in nginx, leaving the frontend vulnerable to clickjacking, MIME sniffing, and other browser-based attacks

These vulnerabilities, if exploited, could allow an attacker to intercept sensitive data in transit, access internal network resources, bypass authentication entirely, and perform cross-site scripting or clickjacking attacks against dashboard users.

### Findings Summary

| Severity | Count |
|----------|-------|
| Critical | 3     |
| High     | 4     |
| Medium   | 6     |
| Low      | 5     |
| **Total**| **18**|

---

## Critical Findings

---

### Finding 1: Insecure SSL/TLS Trust Manager Disables All Certificate Validation

### Summary
The WebClient configuration uses `InsecureTrustManagerFactory.INSTANCE`, which trusts **all** SSL/TLS certificates unconditionally. This completely disables certificate validation for every outbound HTTPS request made by the application, enabling undetectable man-in-the-middle (MITM) attacks on RSS feed fetching, article content retrieval, and GitHub/GitLab/YouTube API calls.

### Details
**File:** `backend/src/main/java/com/sentinel/config/WebClientConfig.java`, lines 20-22

```java
SslContext sslContext = SslContextBuilder.forClient()
    .trustManager(InsecureTrustManagerFactory.INSTANCE)
    .build();
```

`InsecureTrustManagerFactory` is a Netty utility explicitly designed for testing that accepts any certificate — including self-signed, expired, or forged certificates. This WebClient bean is injected into both `SecurityNewsService` and `ExploitDiscoveryService`, meaning **all** outbound HTTP requests (RSS feeds, article content, GitHub/GitLab/YouTube searches) are vulnerable to MITM interception.

An attacker on the network path between the server and any external API could:
1. Intercept RSS feed data and inject malicious articles into the dashboard
2. Intercept GitHub/GitLab search results and inject malicious exploit links
3. Intercept article content pages and inject malicious HTML/JavaScript
4. Steal API tokens or other sensitive data transmitted over HTTPS

### PoC
1. Deploy the application in an environment where an attacker can perform ARP spoofing or control a network proxy
2. Use a tool like `mitmproxy` with a self-signed CA certificate
3. The application will accept the forged certificate without any validation
4. All outbound HTTPS traffic (RSS feeds, GitHub API, etc.) can be intercepted and modified

### Impact
- **Vulnerability Type:** CWE-295: Improper Certificate Validation / CWE-322: Key Chosen Incorrectly
- **Impact:** Complete compromise of data integrity and confidentiality for all outbound HTTPS communications. An attacker can inject malicious content into the threat intelligence dashboard, potentially leading to further exploitation of dashboard users.
- **Who is Impacted:** All users of the SENTINEL CTI Dashboard, as all threat intelligence data could be tampered with in transit.

### Remediation
Remove `InsecureTrustManagerFactory` and use the default JVM trust store:

```java
@Configuration
public class WebClientConfig {

    @Bean
    public WebClient.Builder webClientBuilder() {
        HttpClient httpClient = HttpClient.create()
            .compress(true);

        return WebClient.builder()
            .clientConnector(new ReactorClientHttpConnector(httpClient));
    }
}
```

If custom CA certificates are needed (e.g., corporate proxy), configure them explicitly:

```java
@Bean
public WebClient.Builder webClientBuilder() {
    try {
        KeyStore trustStore = KeyStore.getInstance("PKCS12");
        trustStore.load(new FileInputStream("/app/truststore.p12"), "changeit".toCharArray());
        
        SslContext sslContext = SslContextBuilder.forClient()
            .trustManager(trustStore)
            .build();

        HttpClient httpClient = HttpClient.create()
            .compress(true)
            .secure(sslSpec -> sslSpec.sslContext(sslContext));

        return WebClient.builder()
            .clientConnector(new ReactorClientHttpConnector(httpClient));
    } catch (Exception e) {
        throw new RuntimeException("Failed to configure SSL context", e);
    }
}
```

---

### Finding 2: Server-Side Request Forgery (SSRF) in Article Content Fetching

### Summary
The `fetchArticleContent()` method fetches arbitrary URLs from article data without any URL validation or allowlisting. An attacker who can influence RSS feed data (e.g., by compromising a feed source or via the MITM attack from Finding 1) can make the server send HTTP requests to any internal or external URL, including cloud metadata endpoints, internal services, and localhost services.

### Details
**File:** `backend/src/main/java/com/sentinel/service/SecurityNewsService.java`, lines 255-297 and 302-345

The `fetchArticleContent()` method at line 255 looks up an article by ID, then calls `fetchOriginHtml(article.link())` at line 267. The `article.link()` value comes from RSS feed data and is used directly as a URL:

```java
public ArticleContent fetchArticleContent(String articleId) {
    SecurityNewsArticle article = articleCache.stream()
        .filter(a -> a.id().equals(articleId))
        .findFirst()
        .orElse(null);
    // ...
    String html = fetchOriginHtml(article.link());  // line 267 — URL from RSS feed, no validation
```

The `fetchOriginHtml()` method at line 302 makes HTTP requests to the URL without any validation:

```java
private String fetchOriginHtml(String url) {
    try {
        return webClient.get()
            .uri(url)  // line 304 — arbitrary URL, no allowlist
            .header("User-Agent", BROWSER_UA)
            // ...
            .retrieve()
            .bodyToMono(String.class)
            .timeout(Duration.ofSeconds(15))
            .block();
    } catch (Exception e) {
        // Falls back to Jsoup.connect(url) — also no validation
        Document doc = Jsoup.connect(url)  // line 325 — also arbitrary URL
            .followRedirects(true)  // line 338 — follows redirects, amplifying SSRF
            .get();
```

Additionally, `followRedirects(true)` at line 338 means the server will follow HTTP redirects, allowing an attacker to redirect requests to internal resources after the initial request.

### PoC
1. If an attacker can MITM the RSS feed (trivial due to Finding 1), they inject a feed item with a link like `http://169.254.169.254/latest/meta-data/` (AWS metadata endpoint)
2. A user or the scheduled refresh triggers the feed to be ingested
3. When a user requests `/api/news/{id}/content` for that article, the server fetches the AWS metadata endpoint
4. The response (containing IAM credentials, etc.) is returned in the API response

Alternatively, for local network scanning:
1. Inject a feed item with link `http://localhost:8081/actuator/env` to access Spring Boot actuator endpoints
2. The server fetches its own internal endpoint and returns the data

### Impact
- **Vulnerability Type:** CWE-918: Server-Side Request Forgery (SSRF)
- **Impact:** An attacker can make the server send requests to arbitrary URLs, including internal network services, cloud metadata endpoints (AWS/GCP/Azure), and localhost services. This can lead to credential theft, internal service enumeration, and data exfiltration.
- **Who is Impacted:** All deployments, especially those running on cloud infrastructure where metadata endpoints are accessible.

### Remediation
1. **Implement URL allowlisting** — Only fetch URLs from known, trusted domains:

```java
private static final Set<String> ALLOWED_DOMAINS = Set.of(
    "bleepingcomputer.com", "thehackernews.com", "darkreading.com",
    "krebsonsecurity.com", "securityweek.com", "cisa.gov",
    "exploit-db.com", "cyberscoop.com", "therecord.media",
    "schneier.com", "darknet.org.uk", "grahamcluley.com"
);

private String fetchOriginHtml(String url) {
    try {
        URI uri = new URI(url);
        String host = uri.getHost();
        if (host == null || !isAllowedDomain(host)) {
            throw new IllegalArgumentException("URL domain not in allowlist: " + host);
        }
        if (!uri.getScheme().equals("http") && !uri.getScheme().equals("https")) {
            throw new IllegalArgumentException("Only http/https schemes allowed");
        }
        // ... proceed with fetch
    } catch (URISyntaxException e) {
        throw new IllegalArgumentException("Invalid URL: " + url, e);
    }
}

private boolean isAllowedDomain(String host) {
    for (String allowed : ALLOWED_DOMAINS) {
        if (host.equals(allowed) || host.endsWith("." + allowed)) {
            return true;
        }
    }
    return false;
}
```

2. **Block internal/private IP ranges:**

```java
private void validateNotInternalUrl(URI uri) throws IOException {
    InetAddress address = InetAddress.getByName(uri.getHost());
    if (address.isLoopbackAddress() || address.isSiteLocalAddress() 
        || address.isLinkLocalAddress() || address.isAnyLocalAddress()) {
        throw new IOException("Access to internal addresses is blocked");
    }
    // Block AWS/GCP/Azure metadata endpoints
    if (uri.getHost().equals("169.254.169.254") || uri.getHost().equals("metadata.google.internal")) {
        throw new IOException("Access to cloud metadata endpoints is blocked");
    }
}
```

3. **Limit redirect following** — Set `followRedirects(false)` or limit redirect depth.

---

### Finding 3: Hardcoded Default API Key Across Multiple Files

### Summary
The API key `sentinel-dashboard-key-2024` is hardcoded as a default value in the backend code, Docker image, Docker Compose configuration, and frontend environment file. This key is the sole authentication mechanism for the entire API, and its default value is effectively public knowledge.

### Details
The default API key appears in **5 separate locations**:

1. **`backend/src/main/java/com/sentinel/security/ApiKeyAuthFilter.java`**, line 16:
   ```java
   @Value("${sentinel.api-key:sentinel-dashboard-key-2024}")
   private String configuredApiKey;
   ```

2. **`backend/src/main/resources/application.yml`**, line 24:
   ```yaml
   sentinel:
     api-key: ${SENTINEL_API_KEY:sentinel-dashboard-key-2024}
   ```

3. **`backend/Dockerfile`**, line 27:
   ```dockerfile
   ENV SENTINEL_API_KEY=sentinel-dashboard-key-2024 \
   ```

4. **`docker-compose.yml`**, line 12:
   ```yaml
   - SENTINEL_API_KEY=sentinel-dashboard-key-2024
   ```

5. **`frontend/.env`**, line 2:
   ```
   VITE_API_KEY=sentinel-dashboard-key-2024
   ```

6. **`frontend/src/services/apiClient.js`**, line 2 (fallback):
   ```javascript
   const API_KEY = import.meta.env.VITE_API_KEY || 'sentinel-dashboard-key';
   ```

### PoC
1. Deploy the application using Docker Compose without setting any custom API key
2. The default key `sentinel-dashboard-key-2024` is used
3. Send an API request with the known key:
   ```bash
   curl -H "X-API-Key: sentinel-dashboard-key-2024" http://localhost:8081/api/news
   ```
4. Full API access is granted with the publicly known key

### Impact
- **Vulnerability Type:** CWE-798: Use of Hard-coded Credentials / CWE-259: Hard-Coded Password
- **Impact:** Any attacker who knows the default API key (which is in the source code and Docker images) can access all API endpoints. This is especially critical because the API key is the **only** authentication mechanism.
- **Who is Impacted:** All deployments that don't explicitly override the API key via environment variables.

### Remediation
1. **Remove all hardcoded default values** — The API key should have no default and fail to start if not configured:

```java
@Value("${sentinel.api-key}")  // No default — will fail fast if not set
private String configuredApiKey;
```

2. **Generate a random API key at startup if not set** (for development only):

```java
@Value("${sentinel.api-key:}")
private String configuredApiKey;

@PostConstruct
public void validateApiKey() {
    if (configuredApiKey.isEmpty()) {
        if (isProductionProfile()) {
            throw new IllegalStateException("sentinel.api-key must be set in production");
        }
        configuredApiKey = UUID.randomUUID().toString();
        log.warn("Using randomly generated API key (development only)");
    }
}
```

3. **Remove the API key from the Dockerfile ENV** — Use only Docker Compose environment variables or Docker secrets:

```dockerfile
# Remove this line:
# ENV SENTINEL_API_KEY=sentinel-dashboard-key-2024
```

4. **Use Docker secrets or a vault** for the API key in production.
5. **Never embed the API key in frontend code** — See Finding 4.

---

## High Findings

---

### Finding 4: API Key Exposed in Frontend Client-Side Code

### Summary
The API key is embedded in the frontend JavaScript bundle via the `VITE_API_KEY` environment variable. Vite's `VITE_` prefixed variables are replaced at build time and become part of the client-side JavaScript, making the API key visible to anyone who inspects the browser's developer tools or the built JavaScript files.

### Details
**File:** `frontend/src/services/apiClient.js`, line 2:
```javascript
const API_KEY = import.meta.env.VITE_API_KEY || 'sentinel-dashboard-key';
```

**File:** `frontend/.env`, line 2:
```
VITE_API_KEY=sentinel-dashboard-key-2024
```

Vite documentation explicitly warns that `VITE_` prefixed variables are embedded in the client bundle. After building, the key appears in the JavaScript output:

```javascript
const API_KEY = "sentinel-dashboard-key-2024";
```

This can be verified by:
```bash
grep -r "sentinel-dashboard-key" frontend/dist/
```

### PoC
1. Build the frontend: `cd frontend && npm run build`
2. Search the built files: `grep -r "sentinel-dashboard-key" dist/`
3. The API key appears in plain text in the JavaScript bundle
4. Alternatively, open the application in a browser, open DevTools → Network tab, and observe the `X-API-Key` header on any API request

### Impact
- **Vulnerability Type:** CWE-798: Use of Hard-coded Credentials / CWE-200: Information Exposure
- **Impact:** The API key — the sole authentication mechanism — is publicly exposed. Any user or attacker can extract it from the frontend code and make direct API calls, bypassing the UI entirely.
- **Who is Impacted:** All users and the entire API — authentication is effectively nullified.

### Remediation
The fundamental architecture needs to change. API keys should never be sent from client-side code. Options:

1. **Preferred: Move API calls server-side** — The nginx reverse proxy should inject the API key:

```nginx
# frontend/nginx.conf
location /api/ {
    proxy_pass http://backend:8081;
    proxy_set_header X-API-Key "SERVER_SIDE_KEY";  # Injected from env/vault
    proxy_set_header Host $host;
    # ... other proxy settings
}
```

Then the frontend makes requests without the API key:
```javascript
const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '';
// No API key in frontend code
const headers = {
    'Accept': 'application/json',
    ...options.headers,
};
```

2. **Alternative: Implement proper session-based auth** — Replace API key auth with cookie-based session authentication that the browser handles automatically.

3. **At minimum: Remove the API key from .env and apiClient.js** — If the API key must remain client-side for now, at least remove the hardcoded fallback:
```javascript
const API_KEY = import.meta.env.VITE_API_KEY;
if (!API_KEY) throw new Error('VITE_API_KEY not configured');
```

---

### Finding 5: Spring Security Authorization Disabled — All Endpoints Permit All

### Summary
The Spring Security configuration explicitly sets `.anyRequest().permitAll()`, which means the framework's authorization layer does not enforce any access control. While a custom `ApiKeyAuthFilter` is registered, it operates outside Spring Security's authorization model, creating a fragile and potentially bypassable security architecture.

### Details
**File:** `backend/src/main/java/com/sentinel/security/SecurityConfig.java`, lines 26-29:

```java
.authorizeHttpRequests(auth -> auth
    .requestMatchers("/actuator/health", "/health").permitAll()
    .anyRequest().permitAll()  // ALL requests are permitted!
)
```

This means:
- Spring Security's `AuthorizationManager` always returns `ACCESS_GRANTED` for every request
- The `ApiKeyAuthFilter` runs as a servlet filter but is not integrated into Spring Security's authorization decisions
- If the filter is accidentally bypassed (e.g., via a different filter chain, async dispatch, or error handling), requests will be processed without authentication
- Spring Security's `@PreAuthorize`, `@Secured`, and method-level security annotations will not work

### PoC
1. Send a request without any API key header:
   ```bash
   curl -v http://localhost:8081/api/news
   ```
2. The `ApiKeyAuthFilter` rejects it with 401, but this is filter-level rejection, not framework-level authorization
3. If the filter is removed or bypassed (e.g., via error dispatch), the request would succeed because `permitAll()` is set

To demonstrate the bypass risk, if an exception occurs during filter processing, Spring Security's exception handling may forward the request through a different path that skips the custom filter but still processes it due to `permitAll()`.

### Impact
- **Vulnerability Type:** CWE-863: Incorrect Authorization / CWE-284: Improper Access Control
- **Impact:** The authorization model is fundamentally broken. Security depends entirely on a custom filter with no framework enforcement. Any bypass of the filter (error handling, async dispatch, forward includes) results in unauthenticated access.
- **Who is Impacted:** All API endpoints.

### Remediation
Configure Spring Security to enforce authentication properly:

```java
@Bean
public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http
        .csrf(csrf -> csrf.disable())
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(auth -> auth
            .requestMatchers("/actuator/health", "/health").permitAll()
            .anyRequest().authenticated()  // Require authentication
        )
        .addFilterBefore(apiKeyAuthFilter, UsernamePasswordAuthenticationFilter.class);

    return http.build();
}
```

Additionally, the `ApiKeyAuthFilter` should set a proper `Authentication` object in the `SecurityContextHolder` so that Spring Security recognizes the request as authenticated:

```java
@Override
protected void doFilterInternal(HttpServletRequest request,
                                HttpServletResponse response,
                                FilterChain filterChain) throws ServletException, IOException {
    String requestPath = request.getRequestURI();
    
    if (requestPath.startsWith("/actuator/health") || requestPath.equals("/health")) {
        filterChain.doFilter(request, response);
        return;
    }
    
    String apiKey = request.getHeader(API_KEY_HEADER);
    
    if (apiKey == null || apiKey.isEmpty()) {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"UNAUTHORIZED\",\"message\":\"Missing X-API-Key header\"}");
        return;
    }
    
    if (!MessageDigest.isEqual(configuredApiKey.getBytes(StandardCharsets.UTF_8), 
                                apiKey.getBytes(StandardCharsets.UTF_8))) {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"UNAUTHORIZED\",\"message\":\"Invalid API key\"}");
        return;
    }
    
    // Set authentication in Spring Security context
    Authentication authentication = new PreAuthenticatedAuthenticationToken(apiKey, null, List.of());
    SecurityContextHolder.getContext().setAuthentication(authentication);
    
    filterChain.doFilter(request, response);
}
```

---

### Finding 6: H2 Database with Default Credentials and Auto Server Mode

### Summary
The H2 database is configured with the default superadmin username `sa` and an empty password, and `AUTO_SERVER=TRUE` mode is enabled, which opens an additional TCP port for remote database connections. This allows anyone who can reach the H2 TCP port to connect to the database with full admin access.

### Details
**File:** `backend/src/main/resources/application.yml`, lines 12-15:

```yaml
datasource:
    url: jdbc:h2:file:./data/sentinel-news;MODE=LEGACY;AUTO_SERVER=TRUE
    driver-class-name: org.h2.Driver
    username: sa
    password:
```

`AUTO_SERVER=TRUE` opens a TCP server port (default 9092) that allows remote H2 clients to connect. Combined with `sa`/empty credentials, this provides unauthenticated remote database access.

Additionally, `ddl-auto: update` at line 18 allows Hibernate to modify the database schema automatically, which is dangerous in production.

### PoC
1. Deploy the application with Docker Compose
2. The H2 auto-server port is opened (typically 9092)
3. Connect using the H2 console or JDBC client:
   ```
   jdbc:h2:tcp://localhost:9092/./data/sentinel-news
   Username: sa
   Password: (empty)
   ```
4. Full read/write access to all data including articles and exploit records

### Impact
- **Vulnerability Type:** CWE-798: Hard-coded Credentials / CWE-284: Improper Access Control
- **Impact:** Remote unauthenticated database access. An attacker can read all stored data, modify or delete records, and potentially achieve remote code execution through H2's built-in functions (e.g., `RUNSCRIPT`, `INIT RUNSCRIPT`).
- **Who is Impacted:** All deployments where the H2 TCP port is accessible.

### Remediation
1. **Remove `AUTO_SERVER=TRUE`** — This feature is not needed for a single-instance application:

```yaml
datasource:
    url: jdbc:h2:file:./data/sentinel-news;MODE=LEGACY
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
```

2. **Set a strong database password** via environment variables.
3. **Disable H2 console in production** — Ensure the H2 web console is not accessible:

```yaml
spring:
  h2:
    console:
      enabled: false
```

4. **Use `ddl-auto: validate`** in production instead of `update`.
5. **Consider migrating to PostgreSQL** for production deployments.

---

### Finding 7: XML External Entity (XXE) Processing in RSS Feed Parser

### Summary
The RSS feed XML parser uses `DocumentBuilderFactory` with partial XXE protections. While external DTD loading is disabled, other XXE attack vectors (external general entities and external parameter entities) are not explicitly disabled, potentially allowing XML External Entity attacks through crafted RSS feeds.

### Details
**File:** `backend/src/main/java/com/sentinel/service/SecurityNewsService.java`, lines 59-64:

```java
DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
factory.setNamespaceAware(false);
factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
factory.setValidating(false);
this.documentBuilder = factory.newDocumentBuilder();
```

The configuration disables DTD loading and validation but does not disable:
- `http://xml.org/sax/features/external-general-entities` — General external entities
- `http://xml.org/sax/features/external-parameter-entities` — Parameter external entities

While modern JDKs may have these disabled by default, relying on default behavior is not security-hardened. An attacker who can inject a malicious RSS feed (e.g., via MITM from Finding 1) could craft an XML payload with external entity references to read local files or make SSRF requests.

### PoC
If the JVM defaults allow external entities, a crafted RSS feed containing:
```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE rss [
  <!ENTITY xxe SYSTEM "file:///etc/passwd">
]>
<rss>
  <channel>
    <item>
      <title>&xxe;</title>
      <link>http://example.com</link>
    </item>
  </channel>
</rss>
```
Would cause the parser to read `/etc/passwd` and include its contents in the article title.

### Impact
- **Vulnerability Type:** CWE-611: Improper Restriction of XML External Entity Reference
- **Impact:** Potential local file disclosure and SSRF via crafted RSS feed XML. The impact depends on JVM default settings, which may vary across environments.
- **Who is Impacted:** All deployments where external RSS feeds are fetched.

### Remediation
Add explicit XXE protection features:

```java
DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
factory.setNamespaceAware(false);
factory.setValidating(false);

// Disable external DTDs
factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);

// Disable external entities
factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);

// Disable XInclude processing
factory.setXIncludeAware(false);

this.documentBuilder = factory.newDocumentBuilder();
```

Alternatively, use the OWASP-recommended approach:
```java
factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
```
This completely disallows DOCTYPE declarations, which is the safest option.

---

## Medium Findings

---

### Finding 8: Missing Security Headers in Nginx Configuration

### Summary
The nginx reverse proxy configuration does not set any security headers, leaving the frontend vulnerable to clickjacking, MIME type sniffing, and other browser-based attacks.

### Details
**File:** `frontend/nginx.conf`, lines 1-27

The configuration lacks the following security headers:
- `Content-Security-Policy` (CSP) — No protection against XSS and content injection
- `X-Frame-Options` — No clickjacking protection
- `X-Content-Type-Options` — Browser may MIME-sniff responses
- `Strict-Transport-Security` (HSTS) — No TLS enforcement
- `X-XSS-Protection` — No XSS filter hint
- `Referrer-Policy` — Referrer information may leak
- `Permissions-Policy` — No restriction on browser features

### PoC
1. Deploy the application
2. Send a request and observe the response headers:
   ```bash
   curl -I http://localhost:8080/
   ```
3. No security headers are present
4. The application can be embedded in an iframe on any website (clickjacking)
5. MIME sniffing may cause unexpected content execution

### Impact
- **Vulnerability Type:** CWE-1021: Improper Restriction of Rendered UI Layers / CWE-693: Protection Mechanism Failure
- **Impact:** Clickjacking attacks can trick users into performing unintended actions. MIME sniffing can cause the browser to execute uploaded content as a different type. Without HSTS, TLS stripping attacks are possible.
- **Who is Impacted:** All frontend users.

### Remediation
Add security headers to `frontend/nginx.conf`:

```nginx
server {
    listen 80;
    server_name _;

    # Security headers
    add_header X-Frame-Options "SAMEORIGIN" always;
    add_header X-Content-Type-Options "nosniff" always;
    add_header X-XSS-Protection "1; mode=block" always;
    add_header Referrer-Policy "strict-origin-when-cross-origin" always;
    add_header Content-Security-Policy "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: https:; connect-src 'self' ws: wss:; frame-ancestors 'self';" always;
    add_header Permissions-Policy "camera=(), microphone=(), geolocation=()" always;

    # For production with TLS:
    # add_header Strict-Transport-Security "max-age=31536000; includeSubDomains; preload" always;

    root /usr/share/nginx/html;
    index index.html;

    # ... existing location blocks
}
```

---

### Finding 9: Frontend Nginx Container Runs as Root

### Summary
The frontend Dockerfile uses the `nginx:alpine` base image without explicitly setting a non-root user. By default, the nginx master process runs as root, which increases the impact of any container escape or nginx vulnerability.

### Details
**File:** `frontend/Dockerfile`, lines 11-21:

```dockerfile
FROM nginx:alpine

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 80

HEALTHCHECK --interval=30s --timeout=3s --retries=3 \
  CMD wget -q --spider http://localhost/ || exit 1

CMD ["nginx", "-g", "daemon off;"]
```

No `USER` directive is specified. While nginx worker processes drop privileges to the `nginx` user, the master process continues running as root. If a vulnerability in nginx or a misconfiguration allows code execution, it would be with root privileges inside the container.

### PoC
1. Build and run the frontend container
2. Execute into the container: `docker exec -it sentinel-frontend sh`
3. Check the nginx master process: `ps aux | grep nginx`
4. The master process runs as root (PID 1)

### Impact
- **Vulnerability Type:** CWE-250: Execution with Unnecessary Privileges
- **Impact:** If an attacker exploits a vulnerability in nginx or the container, they gain root-level access inside the container, increasing the potential for container escape and lateral movement.
- **Who is Impacted:** All production deployments.

### Remediation
Add a non-root user to the frontend Dockerfile:

```dockerfile
FROM nginx:alpine

COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html

# Set ownership and run as non-root
RUN chown -R nginx:nginx /usr/share/nginx/html && \
    chown -R nginx:nginx /var/cache/nginx && \
    chown -R nginx:nginx /var/log/nginx && \
    touch /var/run/nginx.pid && \
    chown nginx:nginx /var/run/nginx.pid

USER nginx

EXPOSE 80

HEALTHCHECK --interval=30s --timeout=3s --retries=3 \
  CMD wget -q --spider http://localhost/ || exit 1

CMD ["nginx", "-g", "daemon off;"]
```

---

### Finding 10: Backend Port Directly Exposed to Host Network

### Summary
The Docker Compose configuration maps the backend port 8081 directly to the host, bypassing the nginx reverse proxy. This allows direct API access without nginx's protections (rate limiting, security headers, etc.).

### Details
**File:** `docker-compose.yml`, lines 7-8:

```yaml
ports:
  - "8081:8081"
```

The backend is accessible directly at `http://host:8081`, bypassing the nginx reverse proxy at port 8080. This means:
- No security headers from nginx
- No rate limiting
- No request logging by nginx
- Direct access to Spring Boot actuator endpoints

### PoC
```bash
# Direct access bypassing nginx
curl -H "X-API-Key: sentinel-dashboard-key-2024" http://localhost:8081/api/news
# Access actuator endpoints
curl http://localhost:8081/actuator/health
```

### Impact
- **Vulnerability Type:** CWE-284: Improper Access Control
- **Impact:** The backend API is directly accessible without the protections provided by the nginx reverse proxy. An attacker can bypass any nginx-level security controls.
- **Who is Impacted:** All deployments using Docker Compose.

### Remediation
Remove the backend port mapping and only expose the frontend:

```yaml
services:
  backend:
    # ... 
    # Remove: ports: - "8081:8081"
    expose:
      - "8081"  # Only accessible within the Docker network
    # ...

  frontend:
    ports:
      - "8080:80"
    # ...
```

If the backend port is needed for debugging, bind it to localhost only:
```yaml
ports:
  - "127.0.0.1:8081:8081"  # Only accessible from the host machine
```

---

### Finding 11: No Rate Limiting on API Endpoints

### Summary
There is no rate limiting on any API endpoint, allowing brute-force attacks against the API key and potential denial-of-service attacks.

### Details
Neither Spring Security, the API key filter, nor nginx implement any rate limiting. An attacker can:
- Send unlimited API key guesses (brute force)
- Flood the `/api/news` endpoint with requests (DoS)
- Trigger unlimited feed refreshes via `/api/news/refresh` (resource exhaustion)

### PoC
```bash
# Brute force API key
for i in $(seq 1 10000); do
  curl -s -H "X-API-Key: guess-$i" http://localhost:8081/api/news > /dev/null
done

# DoS via refresh endpoint
for i in $(seq 1 100); do
  curl -s -X POST -H "X-API-Key: sentinel-dashboard-key-2024" http://localhost:8081/api/news/refresh &
done
```

### Impact
- **Vulnerability Type:** CWE-307: Improper Restriction of Excessive Authentication Attempts / CWE-770: Allocation of Resources Without Limits
- **Impact:** Brute-force API key discovery and denial-of-service attacks.
- **Who is Impacted:** All API endpoints.

### Remediation
1. **Add rate limiting in nginx:**

```nginx
# In nginx.conf http block (or a separate conf)
limit_req_zone $binary_remote_addr zone=api:10m rate=10r/s;
limit_req_zone $binary_remote_addr zone=auth:10m rate=5r/m;

server {
    location /api/ {
        limit_req zone=api burst=20 nodelay;
        proxy_pass http://backend:8081;
        # ...
    }
}
```

2. **Add Spring Boot rate limiting** using Bucket4j or Spring Security's built-in support.
3. **Add account lockout** after repeated failed API key attempts.

---

### Finding 12: WebSocket Endpoint Not Authenticated

### Summary
The API key authentication filter does not handle WebSocket handshake authentication. WebSocket connections at `/ws` are not validated, allowing unauthenticated real-time data access.

### Details
**File:** `backend/src/main/java/com/sentinel/security/ApiKeyAuthFilter.java`, lines 28-33:

```java
if (requestPath.startsWith("/actuator/health") ||
    requestPath.equals("/health")) {
    filterChain.doFilter(request, response);
    return;
}
```

The filter only skips health endpoints. WebSocket handshake requests (typically at `/ws` with an `Upgrade: websocket` header) are processed by the filter, but the WebSocket protocol does not support custom headers in the browser API (the `SockJS` client used in the frontend may not send the `X-API-Key` header during handshake).

Additionally, the `SecurityConfig` permits all requests, so even if the filter rejects the WebSocket handshake, Spring Security would allow it.

### PoC
```javascript
// Connect to WebSocket without API key
const socket = new SockJS('http://localhost:8081/ws');
const stompClient = Stomp.over(socket);
stompClient.connect({}, () => {
    stompClient.subscribe('/topic/alerts', (message) => {
        console.log('Received alert:', message.body);
    });
});
```

### Impact
- **Vulnerability Type:** CWE-306: Missing Authentication for Critical Function
- **Impact:** Unauthenticated users can subscribe to WebSocket channels and receive real-time threat intelligence data.
- **Who is Impacted:** All real-time data channels.

### Remediation
1. **Authenticate WebSocket handshakes** — Pass the API key as a query parameter or in the STOMP CONNECT frame:

```java
// In ApiKeyAuthFilter, add WebSocket path handling
if (requestPath.startsWith("/actuator/health") || requestPath.equals("/health")) {
    filterChain.doFilter(request, response);
    return;
}

// For WebSocket, check query parameter
if (requestPath.startsWith("/ws") || requestPath.startsWith("/ws/")) {
    String wsApiKey = request.getParameter("apiKey");
    if (wsApiKey == null || !MessageDigest.isEqual(
            configuredApiKey.getBytes(StandardCharsets.UTF_8),
            wsApiKey.getBytes(StandardCharsets.UTF_8))) {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        return;
    }
    filterChain.doFilter(request, response);
    return;
}
```

2. **Use STOMP-level authentication** — Validate the API key in the STOMP CONNECT frame headers.

---

### Finding 13: Jsoup Content Fetching Follows Redirects Without Limit

### Summary
The `fetchOriginHtml()` fallback uses `Jsoup.connect(url).followRedirects(true)` without limiting the number of redirects. This amplifies the SSRF vulnerability (Finding 2) by allowing an attacker to chain redirects to reach internal resources.

### Details
**File:** `backend/src/main/java/com/sentinel/service/SecurityNewsService.java`, line 338:

```java
Document doc = Jsoup.connect(url)
    .userAgent(BROWSER_UA)
    // ...
    .followRedirects(true)  // No redirect limit
    .get();
```

An attacker can set up a redirect chain:
1. `https://evil.com/redirect1` → `https://evil.com/redirect2`
2. `https://evil.com/redirect2` → `http://169.254.169.254/latest/meta-data/`

The server follows both redirects, ultimately fetching the cloud metadata endpoint.

### Impact
- **Vulnerability Type:** CWE-601: URL Redirection to Untrusted Site (Open Redirect)
- **Impact:** Amplifies the SSRF vulnerability by allowing redirect-based access to internal resources that would otherwise be blocked by URL validation.
- **Who is Impacted:** All deployments using the article content fetching feature.

### Remediation
Disable redirect following or implement a custom redirect handler with a limit:

```java
Document doc = Jsoup.connect(url)
    .userAgent(BROWSER_UA)
    .followRedirects(false)  // Don't follow redirects automatically
    .get();

// Or implement manual redirect handling with a limit:
private static final int MAX_REDIRECTS = 3;

private String fetchWithRedirectLimit(String url, int redirectsRemaining) {
    if (redirectsRemaining <= 0) throw new RuntimeException("Too many redirects");
    // ... fetch and check for 3xx responses, validate redirect URL against allowlist
}
```

---

## Low Findings

---

### Finding 14: API Key Comparison Vulnerable to Timing Attacks

### Summary
The API key comparison uses `String.equals()`, which is vulnerable to timing side-channel attacks. An attacker can determine the API key character-by-character by measuring response times.

### Details
**File:** `backend/src/main/java/com/sentinel/security/ApiKeyAuthFilter.java`, line 44:

```java
if (!configuredApiKey.equals(apiKey)) {
```

`String.equals()` returns `false` as soon as it finds a mismatching character, making the comparison time proportional to the number of matching characters. While timing attacks over networks are difficult, they are feasible in low-latency environments (e.g., same data center).

### PoC
1. Send many requests with API keys that share increasing prefixes with the real key
2. Measure response times for each prefix length
3. Longer matching prefixes result in slightly longer comparison times
4. Statistical analysis reveals the key character by character

### Impact
- **Vulnerability Type:** CWE-208: Observable Timing Discrepancy
- **Impact:** Theoretical API key recovery via timing side-channel. Practical exploitation requires many requests and low network jitter.
- **Who is Impacted:** The API key authentication mechanism.

### Remediation
Use constant-time comparison:

```java
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

if (!MessageDigest.isEqual(
        configuredApiKey.getBytes(StandardCharsets.UTF_8),
        apiKey.getBytes(StandardCharsets.UTF_8))) {
    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    // ...
}
```

---

### Finding 15: No Input Validation on Search Query Parameter

### Summary
The search endpoint accepts a `q` parameter without length or format validation. While the search is performed in-memory (not SQL), extremely long queries could cause excessive CPU usage during the string matching operations.

### Details
**File:** `backend/src/main/java/com/sentinel/controller/SecurityNewsController.java`, lines 64-75:

```java
@GetMapping("/search")
public ResponseEntity<PaginatedResponse<SecurityNewsArticle>> searchNews(
        @RequestParam String q,
        @RequestParam(required = false) String source,
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int size) {
    PaginatedResponse<SecurityNewsArticle> result = newsService.searchArticles(q, source, page, size);
```

No validation on `q` length, format, or content. The `page` and `size` parameters also lack upper bound validation.

### PoC
```bash
# Extremely long search query
python3 -c "print('q=' + 'A' * 10000000)" | xargs -0 curl -G --data-urlencode "http://localhost:8081/api/news/search" -H "X-API-Key: sentinel-dashboard-key-2024"

# Negative page/size values
curl "http://localhost:8081/api/news/search?q=test&page=-1&size=999999" -H "X-API-Key: sentinel-dashboard-key-2024"
```

### Impact
- **Vulnerability Type:** CWE-20: Improper Input Validation
- **Impact:** Potential denial of service through excessive memory/CPU consumption with very long search queries or extreme pagination values.
- **Who is Impacted:** The search API endpoint.

### Remediation
Add input validation:

```java
@GetMapping("/search")
public ResponseEntity<PaginatedResponse<SecurityNewsArticle>> searchNews(
        @RequestParam @Size(min = 1, max = 200) String q,
        @RequestParam(required = false) @Size(max = 100) String source,
        @RequestParam(defaultValue = "1") @Min(1) @Max(1000) int page,
        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
```

Or add manual validation:
```java
if (q == null || q.length() > 200) {
    return ResponseEntity.badRequest().body(Map.of("error", "Search query too long (max 200 characters)"));
}
if (size > 100) size = 100;
if (page < 1) page = 1;
```

---

### Finding 16: Missing .gitignore for Environment Files

### Summary
No `.gitignore` file was found at the project root or in the frontend directory. The `frontend/.env` file containing the API key (`VITE_API_KEY=sentinel-dashboard-key-2024`) could be committed to version control, exposing the API key in the repository history.

### Details
The `frontend/.env` file contains:
```
VITE_API_KEY=sentinel-dashboard-key-2024
```

Without a `.gitignore` excluding `.env` files, this secret could be committed to the Git repository. Even if removed later, it would remain in the commit history.

### PoC
1. Initialize a git repository in the project
2. Run `git add .` and `git commit`
3. The `.env` file with the API key is committed
4. Run `git log -p -- frontend/.env` to see the API key in the commit history

### Impact
- **Vulnerability Type:** CWE-200: Information Exposure
- **Impact:** API key exposure in version control history. If the repository is public or shared, the API key is permanently exposed.
- **Who is Impacted:** All deployments where the repository is accessible.

### Remediation
Create a `.gitignore` file at the project root:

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
*.mv.db
*.trace.db
data/

# IDE
.idea/
*.iml
.vscode/
```

If `.env` has already been committed, rotate the API key and use `git filter-branch` or `git-filter-repo` to remove it from history.

---

### Finding 17: Unauthenticated Health Endpoint Information Disclosure

### Summary
The health endpoint returns application metadata (application name, timestamp) without authentication. While health checks are typically unauthenticated, the response includes more information than necessary.

### Details
**File:** `backend/src/main/java/com/sentinel/controller/HealthController.java`, lines 12-19:

```java
@GetMapping("/health")
public ResponseEntity<Map<String, Object>> health() {
    return ResponseEntity.ok(Map.of(
        "status", "UP",
        "application", "sentinel-cti-dashboard",
        "timestamp", java.time.Instant.now().toString()
    ));
}
```

Additionally, the Spring Boot actuator health endpoint at `/actuator/health` is also unauthenticated. Depending on actuator configuration, this could expose detailed health information including database connectivity, disk space, and other internal details.

### Impact
- **Vulnerability Type:** CWE-200: Information Exposure
- **Impact:** Minor information disclosure about the application identity and server time. Low risk but contributes to reconnaissance.
- **Who is Impacted:** Information about the application is available to unauthenticated users.

### Remediation
Minimize health endpoint information:

```java
@GetMapping("/health")
public ResponseEntity<Map<String, String>> health() {
    return ResponseEntity.ok(Map.of("status", "UP"));
}
```

Restrict actuator endpoints in production:
```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info
  endpoint:
    health:
      show-details: never
```

---

### Finding 18: Hibernate ddl-auto Set to update in Production Configuration

### Summary
The JPA configuration uses `ddl-auto: update`, which allows Hibernate to automatically modify the database schema on startup. This is dangerous in production as it can lead to unintended schema changes, data loss, or schema corruption.

### Details
**File:** `backend/src/main/resources/application.yml`, line 18:

```yaml
jpa:
    hibernate:
        ddl-auto: update
```

In production, `ddl-auto: update` can:
- Modify table schemas unexpectedly
- Not handle column removals (only additions)
- Fail to apply constraints properly
- Cause data loss if column types change

### Impact
- **Vulnerability Type:** CWE-362: Concurrent Execution Using Shared Resource with Improper Synchronization
- **Impact:** Unintended schema modifications in production. Low risk of data loss but high risk of deployment issues.
- **Who is Impacted:** Production database deployments.

### Remediation
Use different settings per environment:

```yaml
# application.yml (production defaults)
spring:
  jpa:
    hibernate:
      ddl-auto: validate

# application-dev.yml (development only)
spring:
  jpa:
    hibernate:
      ddl-auto: update
```

Use Flyway or Liquibase for controlled database migrations in production.

---

## Prioritized Remediation Roadmap

### Phase 1: Immediate — Critical Fixes (0-3 days)

| Priority | Finding | Effort | Risk Reduction |
|----------|---------|--------|----------------|
| 1 | F1: Remove InsecureTrustManagerFactory | Low | Critical — Eliminates MITM on all outbound requests |
| 2 | F3: Remove hardcoded API key defaults | Low | Critical — Eliminates default credential exploitation |
| 3 | F5: Fix SecurityConfig to use `.authenticated()` | Low | Critical — Enables framework-level authorization |
| 4 | F4: Move API key to server-side (nginx proxy) | Medium | Critical — Eliminates client-side credential exposure |

### Phase 2: Short-term — High Severity Fixes (3-7 days)

| Priority | Finding | Effort | Risk Reduction |
|----------|---------|--------|----------------|
| 5 | F2: Add URL allowlisting for SSRF prevention | Medium | High — Prevents SSRF in article content fetching |
| 6 | F6: Secure H2 database (remove AUTO_SERVER, set password) | Low | High — Prevents remote DB access |
| 7 | F7: Add XXE protections to XML parser | Low | High — Prevents XML entity attacks |
| 8 | F10: Remove backend port exposure from Docker Compose | Low | Medium — Eliminates direct API access bypass |

### Phase 3: Medium-term — Medium Severity Fixes (1-2 weeks)

| Priority | Finding | Effort | Risk Reduction |
|----------|---------|--------|----------------|
| 9 | F8: Add security headers to nginx | Low | Medium — Protects against browser-based attacks |
| 10 | F9: Run nginx as non-root user | Low | Medium — Reduces container escape impact |
| 11 | F11: Implement rate limiting | Medium | Medium — Prevents brute force and DoS |
| 12 | F12: Authenticate WebSocket connections | Medium | Medium — Prevents unauthenticated real-time access |
| 13 | F13: Limit redirect following in Jsoup | Low | Medium — Reduces SSRF amplification |

### Phase 4: Long-term — Low Severity and Hardening (2-4 weeks)

| Priority | Finding | Effort | Risk Reduction |
|----------|---------|--------|----------------|
| 14 | F14: Use constant-time API key comparison | Low | Low — Eliminates timing side-channel |
| 15 | F15: Add input validation to search endpoint | Low | Low — Prevents resource exhaustion |
| 16 | F16: Add .gitignore for environment files | Low | Low — Prevents credential exposure in VCS |
| 17 | F17: Minimize health endpoint information | Low | Low — Reduces reconnaissance surface |
| 18 | F18: Change ddl-auto to validate in production | Low | Low — Prevents unintended schema changes |

### Additional Hardening Recommendations

1. **Implement TLS/SSL** — All traffic should be encrypted in production. Add TLS termination at nginx or use a load balancer.
2. **Add dependency scanning** — Integrate OWASP Dependency-Check or Snyk into the CI/CD pipeline to detect vulnerable dependencies.
3. **Add a Web Application Firewall (WAF)** — Consider ModSecurity or AWS WAF for additional protection.
4. **Implement audit logging** — Log all API requests with timestamps, source IPs, and outcomes for forensic analysis.
5. **Add container security scanning** — Use Trivy or Grype to scan Docker images for vulnerabilities before deployment.
6. **Implement secrets management** — Use HashiCorp Vault, AWS Secrets Manager, or Docker secrets instead of environment variables for sensitive configuration.
7. **Consider replacing API key auth** — API keys are a weak authentication mechanism. Consider OAuth 2.0 / OpenID Connect for production use.

---

*Report generated by Jordan (Security Researcher) — Ghost Threat Intelligence Platform Security Assessment*