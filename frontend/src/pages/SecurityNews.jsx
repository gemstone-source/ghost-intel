import { useState, useEffect, useCallback } from 'react';
import apiClient from '../services/apiClient';
import LoadingSpinner from '../components/LoadingSpinner';
import NewsReader from '../components/NewsReader';

const SOURCE_COLORS = {
  'BleepingComputer': '#ff6b6b',
  'The Hacker News': '#4ecdc4',
  'Dark Reading': '#95e1d3',
  'Krebs on Security': '#fce38a',
  'SecurityWeek': '#a8e6cf',
  'CISA Advisories': '#c9b6e4',
  'Exploit-DB': '#ff8b94',
};

const SEV_COLORS = {
  CRITICAL: '#ff0033',
  HIGH: '#ff8800',
  MEDIUM: '#ffdd00',
  LOW: '#44aaff',
};

const SEV_BG = {
  CRITICAL: 'rgba(255,0,51,0.15)',
  HIGH: 'rgba(255,136,0,0.15)',
  MEDIUM: 'rgba(255,221,0,0.15)',
  LOW: 'rgba(68,170,255,0.15)',
};

function formatTimeAgo(timestamp) {
  if (!timestamp) return '';
  const now = new Date();
  const then = new Date(timestamp);
  const diffMs = now - then;
  const diffMin = Math.floor(diffMs / 60000);
  const diffHr = Math.floor(diffMin / 60);
  const diffDay = Math.floor(diffHr / 24);
  if (diffDay > 0) return `${diffDay}d ago`;
  if (diffHr > 0) return `${diffHr}h ago`;
  if (diffMin > 0) return `${diffMin}m ago`;
  return 'just now';
}

function highlightMatch(text, query) {
  if (!query || !text) return text;
  const q = query.trim();
  if (!q) return text;
  const regex = new RegExp(`(${q.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')})`, 'gi');
  const parts = text.split(regex);
  return parts.map((part, i) =>
    regex.test(part) ? <mark key={i} style={{ backgroundColor: 'var(--accent-cyan-a25)', color: 'var(--accent-green)', padding: '0 2px', borderRadius: '2px' }}>{part}</mark> : part
  );
}

function SecurityNews() {
  const [articles, setArticles] = useState([]);
  const [totalCount, setTotalCount] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [selectedSource, setSelectedSource] = useState('');
  const [page, setPage] = useState(1);
  const [sources, setSources] = useState([]);
  const [refreshing, setRefreshing] = useState(false);
  const [status, setStatus] = useState(null);
  const [selectedArticle, setSelectedArticle] = useState(null);
  const [searchQuery, setSearchQuery] = useState('');
  const [debouncedSearch, setDebouncedSearch] = useState('');
  const [articleCves, setArticleCves] = useState({});
  const [articlePocs, setArticlePocs] = useState({});
  const [articleRelevance, setArticleRelevance] = useState({});
  const [relevantOnly, setRelevantOnly] = useState(false);
  const pageSize = 20;

  useEffect(() => {
    const timer = setTimeout(() => setDebouncedSearch(searchQuery), 300);
    return () => clearTimeout(timer);
  }, [searchQuery]);

  const fetchNews = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);
      const params = { page, size: pageSize };
      if (selectedSource) params.source = selectedSource;
      const endpoint = debouncedSearch ? '/api/news/search' : '/api/news';
      if (debouncedSearch) params.q = debouncedSearch;
      const { data } = await apiClient.get(endpoint, params);
      setArticles(data.items || []);
      setTotalCount(data.totalCount || 0);
      fetchCveBadges(data.items || []);
      fetchPocBadges(data.items || []);
      fetchRelevanceBadges(data.items || []);
    } catch (err) {
      setError(err.message || 'Failed to fetch news');
    } finally {
      setLoading(false);
    }
  }, [page, selectedSource, debouncedSearch]);

  const fetchSources = useCallback(async () => {
    try {
      const { data } = await apiClient.get('/api/news/sources');
      setSources(data || []);
    } catch (err) {}
  }, []);

  const fetchStatus = useCallback(async () => {
    try {
      const { data } = await apiClient.get('/api/news/status');
      setStatus(data);
    } catch (err) {}
  }, []);

  const fetchCveBadges = async (items) => {
    if (!items || items.length === 0) return;
    try {
      const ids = items.map((a) => a.id).join(',');
      const { data } = await apiClient.get('/api/cves/for-articles', { ids });
      setArticleCves(data || {});
    } catch (err) {
      setArticleCves({});
    }
  };

  const fetchPocBadges = async (items) => {
    if (!items || items.length === 0) return;
    try {
      const ids = items.map((a) => a.id).join(',');
      const { data } = await apiClient.get('/api/pocs/for-articles', { ids });
      setArticlePocs(data || {});
    } catch (err) {
      setArticlePocs({});
    }
  };

  const fetchRelevanceBadges = async (items) => {
    if (!items || items.length === 0) return;
    try {
      const ids = items.map((a) => a.id).join(',');
      const { data } = await apiClient.get('/api/watchlist/match-articles', { ids });
      setArticleRelevance(data || {});
    } catch (err) {
      setArticleRelevance({});
    }
  };

  useEffect(() => {
    fetchSources();
    fetchStatus();
  }, [fetchSources, fetchStatus]);

  useEffect(() => {
    fetchNews();
  }, [fetchNews]);

  const handleRefresh = async () => {
    try {
      setRefreshing(true);
      await apiClient.post('/api/news/refresh');
      await fetchStatus();
      setPage(1);
      await fetchNews();
    } catch (err) {
      setError(err.message || 'Refresh failed');
    } finally {
      setRefreshing(false);
    }
  };

  const handleSourceChange = (source) => {
    setSelectedSource(source);
    setPage(1);
  };

  const totalPages = Math.ceil(totalCount / pageSize);

  return (
    <div style={{ padding: 'var(--space-6)', maxWidth: '1200px', margin: '0 auto' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 'var(--space-5)' }}>
        <div>
          <h1 style={{ fontSize: 'var(--text-2xl)', fontWeight: 700, color: 'var(--text-primary)', margin: 0 }}>
            Security News Feed
          </h1>
          <p style={{ color: 'var(--text-secondary)', fontSize: 'var(--text-sm)', marginTop: 'var(--space-2)' }}>
            Aggregated threat intelligence news from {sources.length} sources
            {status && status.totalArticles > 0 && ` · ${status.totalArticles} articles cached`}
            {status && status.lastRefreshAt && status.lastRefreshAt !== 'never' && ` · Last refresh: ${formatTimeAgo(status.lastRefreshAt)}`}
          </p>
        </div>
        <button
          onClick={handleRefresh}
          disabled={refreshing}
          style={{
            padding: 'var(--space-2) var(--space-4)',
            borderRadius: 'var(--radius-md)',
            border: '1px solid var(--border-primary)',
            backgroundColor: 'var(--bg-tertiary)',
            color: 'var(--accent-cyan)',
            cursor: refreshing ? 'not-allowed' : 'pointer',
            fontSize: 'var(--text-sm)',
            fontFamily: 'var(--font-mono)',
            opacity: refreshing ? 0.6 : 1,
          }}
        >
          {refreshing ? '↻ Refreshing...' : '↻ Refresh Feeds'}
        </button>
      </div>

      <div style={{ position: 'relative', marginBottom: 'var(--space-5)' }}>
        <input
          type="text"
          value={searchQuery}
          onChange={(e) => { setSearchQuery(e.target.value); setPage(1); }}
          placeholder="Search articles by title, description, source, author, or category..."
          style={{
            width: '100%',
            padding: 'var(--space-3) var(--space-4) var(--space-3) var(--space-10)',
            borderRadius: 'var(--radius-md)',
            border: '1px solid var(--border-primary)',
            backgroundColor: 'var(--bg-secondary)',
            color: 'var(--text-primary)',
            fontSize: 'var(--text-sm)',
            fontFamily: 'var(--font-mono)',
            outline: 'none',
            transition: 'border-color var(--transition-fast)',
          }}
          onFocus={(e) => { e.target.style.borderColor = 'var(--accent-green)'; }}
          onBlur={(e) => { e.target.style.borderColor = 'var(--border-primary)'; }}
        />
        <span style={{
          position: 'absolute',
          left: 'var(--space-4)',
          top: '50%',
          transform: 'translateY(-50%)',
          color: 'var(--text-muted)',
          fontSize: 'var(--text-base)',
          pointerEvents: 'none',
        }}>
          ⌕
        </span>
        {searchQuery && (
          <button
            onClick={() => { setSearchQuery(''); setPage(1); }}
            style={{
              position: 'absolute',
              right: 'var(--space-3)',
              top: '50%',
              transform: 'translateY(-50%)',
              background: 'none',
              border: 'none',
              color: 'var(--text-muted)',
              cursor: 'pointer',
              fontSize: 'var(--text-base)',
              padding: 'var(--space-1)',
            }}
          >
            ✕
          </button>
        )}
      </div>

      {debouncedSearch && !loading && (
        <div style={{ marginBottom: 'var(--space-4)', color: 'var(--text-secondary)', fontSize: 'var(--text-sm)', fontFamily: 'var(--font-mono)' }}>
          {totalCount > 0
            ? `Found ${totalCount} article${totalCount !== 1 ? 's' : ''} matching "${debouncedSearch}"`
            : `No articles found matching "${debouncedSearch}"`}
        </div>
      )}

      <div style={{ display: 'flex', gap: 'var(--space-2)', marginBottom: 'var(--space-5)', flexWrap: 'wrap', alignItems: 'center' }}>
        <button
          onClick={() => setRelevantOnly(!relevantOnly)}
          style={{
            padding: 'var(--space-1) var(--space-3)',
            borderRadius: 'var(--radius-sm)',
            border: '1px solid',
            borderColor: relevantOnly ? 'var(--accent-green)' : 'var(--border-primary)',
            backgroundColor: relevantOnly ? 'rgba(78,205,196,0.1)' : 'transparent',
            color: relevantOnly ? 'var(--accent-green)' : 'var(--text-secondary)',
            cursor: 'pointer',
            fontSize: 'var(--text-xs)',
            fontFamily: 'var(--font-mono)',
            fontWeight: 600,
          }}
        >
          Relevant to us
        </button>
        <span style={{ color: 'var(--text-muted)', fontSize: 'var(--text-xs)' }}>|</span>
        <button
          onClick={() => handleSourceChange('')}
          style={{
            padding: 'var(--space-1) var(--space-3)',
            borderRadius: 'var(--radius-sm)',
            border: '1px solid',
            borderColor: !selectedSource ? 'var(--accent-cyan)' : 'var(--border-primary)',
            backgroundColor: !selectedSource ? 'rgba(0, 212, 255, 0.1)' : 'transparent',
            color: !selectedSource ? 'var(--accent-cyan)' : 'var(--text-secondary)',
            cursor: 'pointer',
            fontSize: 'var(--text-xs)',
            fontFamily: 'var(--font-mono)',
          }}
        >
          All Sources
        </button>
        {sources.map((source) => {
          const active = selectedSource === source;
          const color = SOURCE_COLORS[source] || '#888';
          return (
            <button
              key={source}
              onClick={() => handleSourceChange(source)}
              style={{
                padding: 'var(--space-1) var(--space-3)',
                borderRadius: 'var(--radius-sm)',
                border: '1px solid',
                borderColor: active ? color : 'var(--border-primary)',
                backgroundColor: active ? `${color}20` : 'transparent',
                color: active ? color : 'var(--text-secondary)',
                cursor: 'pointer',
                fontSize: 'var(--text-xs)',
                fontFamily: 'var(--font-mono)',
              }}
            >
              {source}
            </button>
          );
        })}
      </div>

      {error && (
        <div style={{ padding: 'var(--space-4)', backgroundColor: 'rgba(255, 107, 107, 0.1)', borderRadius: 'var(--radius-md)', color: '#ff6b6b', marginBottom: 'var(--space-4)' }}>
          {error}
        </div>
      )}

      {loading ? (
        <LoadingSpinner />
      ) : articles.length === 0 ? (
        <div style={{ textAlign: 'center', padding: 'var(--space-8)', color: 'var(--text-muted)' }}>
          {debouncedSearch
            ? `No articles found matching "${debouncedSearch}". Try a different search term.`
            : 'No articles found. Try refreshing the feeds.'}
        </div>
      ) : relevantOnly && !articles.some((a) => articleRelevance[a.id]) ? (
        <div style={{ textAlign: 'center', padding: 'var(--space-8)', color: 'var(--text-muted)' }}>
          No articles match your watchlist on this page. Try adding watchlist entries or checking other pages.
        </div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 'var(--space-3)' }}>
          {articles.filter((a) => !relevantOnly || articleRelevance[a.id]).map((article) => {
            const color = SOURCE_COLORS[article.source] || '#888';
            return (
              <div
                key={article.id}
                role="button"
                tabIndex={0}
                onClick={() => setSelectedArticle({ ...article, sourceColor: color })}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' || e.key === ' ') {
                    e.preventDefault();
                    setSelectedArticle({ ...article, sourceColor: color });
                  }
                }}
                style={{
                  padding: 'var(--space-4)',
                  backgroundColor: 'var(--bg-secondary)',
                  borderRadius: 'var(--radius-md)',
                  border: '1px solid var(--border-primary)',
                  borderLeft: `3px solid ${color}`,
                  transition: 'all var(--transition-fast)',
                  cursor: 'pointer',
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 'var(--space-3)' }}>
                  <div style={{ flex: 1, minWidth: 0 }}>
                    <div
                      style={{
                        color: 'var(--text-primary)',
                        fontSize: 'var(--text-base)',
                        fontWeight: 600,
                        textDecoration: 'none',
                        display: 'block',
                        marginBottom: 'var(--space-2)',
                        lineHeight: 1.4,
                      }}
                    >
                      {highlightMatch(article.title, debouncedSearch)}
                    </div>
                    {article.description && (
                      <p style={{
                        color: 'var(--text-secondary)',
                        fontSize: 'var(--text-sm)',
                        margin: 0,
                        lineHeight: 1.5,
                        display: '-webkit-box',
                        WebkitLineClamp: 2,
                        WebkitBoxOrient: 'vertical',
                        overflow: 'hidden',
                      }}>
                        {highlightMatch(article.description, debouncedSearch)}
                      </p>
                    )}
                  </div>
                </div>
                <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-3)', marginTop: 'var(--space-3)', flexWrap: 'wrap' }}>
                  <span
                    style={{
                      padding: '2px var(--space-2)',
                      borderRadius: 'var(--radius-sm)',
                      backgroundColor: `${color}20`,
                      color: color,
                      fontSize: 'var(--text-xs)',
                      fontFamily: 'var(--font-mono)',
                      fontWeight: 600,
                    }}
                  >
                    {article.source}
                  </span>
                  {articleRelevance[article.id] && (
                    <span
                      title={`Matches watchlist: ${articleRelevance[article.id]}`}
                      style={{
                        padding: '2px var(--space-2)',
                        borderRadius: 'var(--radius-sm)',
                        backgroundColor: 'rgba(78,205,196,0.15)',
                        color: '#4ecdc4',
                        fontSize: 'var(--text-xs)',
                        fontFamily: 'var(--font-mono)',
                        fontWeight: 600,
                        cursor: 'help',
                      }}
                    >
                      Relevant
                    </span>
                  )}
                  {articleCves[article.id]?.map((cve, ci) => (
                    <span
                      key={ci}
                      title={`CVE: ${cve.cveId}${cve.cvssScore != null ? ` · CVSS ${cve.cvssScore.toFixed(1)}` : ''}${cve.epssPercentile != null ? ` · EPSS ${(cve.epssPercentile * 100).toFixed(1)}%` : ''}${cve.hasPoc ? ' · PoC available' : ''}`}
                      style={{
                        padding: '2px var(--space-2)',
                        borderRadius: 'var(--radius-sm)',
                        backgroundColor: cve.kevFlag ? 'rgba(255,0,51,0.15)' : SEV_BG[cve.cvssSeverity] || 'var(--bg-tertiary)',
                        color: cve.kevFlag ? '#ff0033' : SEV_COLORS[cve.cvssSeverity] || 'var(--text-muted)',
                        fontSize: 'var(--text-xs)',
                        fontFamily: 'var(--font-mono)',
                        fontWeight: 600,
                        cursor: 'help',
                      }}
                    >
                      {cve.kevFlag ? 'KEV' : cve.cvssSeverity || 'CVE'}
                    </span>
                  ))}
                  {articlePocs[article.id] > 0 && (
                    <span
                      title={`${articlePocs[article.id]} PoC${articlePocs[article.id] !== 1 ? 's' : ''} available — unverified, review in a sandbox`}
                      style={{
                        padding: '2px var(--space-2)',
                        borderRadius: 'var(--radius-sm)',
                        backgroundColor: 'rgba(255, 136, 0, 0.12)',
                        color: '#ff8800',
                        fontSize: 'var(--text-xs)',
                        fontFamily: 'var(--font-mono)',
                        fontWeight: 600,
                        cursor: 'help',
                      }}
                    >
                      {articlePocs[article.id]} PoC
                    </span>
                  )}
                  {article.author && (
                    <span style={{ color: 'var(--text-muted)', fontSize: 'var(--text-xs)' }}>
                      {article.author}
                    </span>
                  )}
                  <span style={{ color: 'var(--text-muted)', fontSize: 'var(--text-xs)' }}>
                    {formatTimeAgo(article.publishedAt)}
                  </span>
                  {article.categories && article.categories.length > 0 && (
                    <div style={{ display: 'flex', gap: 'var(--space-1)', flexWrap: 'wrap' }}>
                      {article.categories.slice(0, 3).map((cat, i) => (
                        <span
                          key={i}
                          style={{
                            padding: '1px var(--space-2)',
                            borderRadius: 'var(--radius-sm)',
                            backgroundColor: 'var(--bg-tertiary)',
                            color: 'var(--text-muted)',
                            fontSize: '10px',
                          }}
                        >
                          {cat}
                        </span>
                      ))}
                    </div>
                  )}
                </div>
              </div>
            );
          })}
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

      {selectedArticle && (
        <NewsReader
          article={selectedArticle}
          onClose={() => setSelectedArticle(null)}
        />
      )}
    </div>
  );
}

export default SecurityNews;