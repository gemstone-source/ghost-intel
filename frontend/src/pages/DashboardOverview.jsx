import { useState, useEffect, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import apiClient from '../services/apiClient';
import MetricCard from '../components/MetricCard';
import LoadingSpinner from '../components/LoadingSpinner';

const SOURCE_COLORS = {
  'BleepingComputer': '#ff6b6b',
  'The Hacker News': '#4ecdc4',
  'Dark Reading': '#95e1d3',
  'Krebs on Security': '#fce38a',
  'SecurityWeek': '#a8e6cf',
  'CISA Advisories': '#c9b6e4',
  'Exploit-DB': '#ff8b94',
  'CyberScoop': '#a0d8ef',
  'The Record': '#f4a261',
  'Schneier on Security': '#e9c46a',
  'Darknet': '#9b5de5',
  'Graham Cluley': '#00bbf9',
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

function DashboardOverview() {
  const navigate = useNavigate();
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [articleRelevance, setArticleRelevance] = useState({});
  const [relevantOnly, setRelevantOnly] = useState(false);

  const fetchOverview = useCallback(async () => {
    try {
      const { data: overview } = await apiClient.get('/api/dashboard/overview');
      setData(overview);
      setError(null);
      const recent = overview?.recentArticles || [];
      if (recent.length > 0) {
        try {
          const ids = recent.map((a) => a.id).join(',');
          const { data: rel } = await apiClient.get('/api/watchlist/match-articles', { ids });
          setArticleRelevance(rel || {});
        } catch {
          setArticleRelevance({});
        }
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchOverview();
  }, [fetchOverview]);

  if (loading) return <LoadingSpinner text="INITIALIZING DASHBOARD" />;
  if (error) {
    return (
      <div className="page">
        <h1 className="page__title">Dashboard Overview</h1>
        <div className="card" style={{ borderColor: 'var(--accent-red)' }}>
          <p style={{ color: 'var(--accent-red)' }}>Error loading dashboard: {error}</p>
          <button className="btn btn--primary" style={{ marginTop: 'var(--space-4)' }} onClick={fetchOverview}>
            Retry
          </button>
        </div>
      </div>
    );
  }

  const metrics = data?.metrics || { totalArticles: 0, totalSources: 0, articlesToday: 0, articlesThisWeek: 0 };
  const recentArticles = data?.recentArticles || [];
  const articlesBySource = data?.articlesBySource || {};
  const maxSourceCount = Math.max(...Object.values(articlesBySource), 1);

  return (
    <div className="page">
      <h1 className="page__title">Dashboard Overview</h1>

      <div className="grid-4" style={{ marginBottom: 'var(--space-6)' }}>
        <MetricCard label="Total Articles" value={metrics.totalArticles} icon="📰" />
        <MetricCard label="Sources" value={metrics.totalSources} icon="📡" />
        <MetricCard label="Articles Today" value={metrics.articlesToday} icon="📅" />
        <MetricCard label="Articles This Week" value={metrics.articlesThisWeek} icon="📊" />
      </div>

      <div style={{ marginBottom: 'var(--space-6)' }}>
        <MetricCard label="PoCs Found This Week" value={data?.pocsThisWeek ?? 0} icon="⚡" />
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 'var(--space-6)', marginBottom: 'var(--space-6)' }}>
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-3)', marginBottom: 'var(--space-4)' }}>
            <h2 style={{ fontSize: 'var(--text-lg)', fontWeight: 600, color: 'var(--text-primary)', margin: 0 }}>
              Recent Articles
            </h2>
            <button
              onClick={() => setRelevantOnly(!relevantOnly)}
              style={{
                padding: '2px var(--space-2)',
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
          </div>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 'var(--space-3)' }}>
            {recentArticles.filter((a) => !relevantOnly || articleRelevance[a.id]).map((article) => {
              const color = SOURCE_COLORS[article.source] || '#888';
              return (
                <div
                  key={article.id}
                  role="button"
                  tabIndex={0}
                  onClick={() => navigate('/news')}
                  onKeyDown={(e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); navigate('/news'); } }}
                  style={{
                    padding: 'var(--space-3) var(--space-4)',
                    backgroundColor: 'var(--bg-secondary)',
                    borderRadius: 'var(--radius-md)',
                    border: '1px solid var(--border-primary)',
                    borderLeft: `3px solid ${color}`,
                    cursor: 'pointer',
                    transition: 'all var(--transition-fast)',
                  }}
                >
                  <div style={{
                    color: 'var(--text-primary)',
                    fontSize: 'var(--text-sm)',
                    fontWeight: 600,
                    marginBottom: 'var(--space-1)',
                    lineHeight: 1.4,
                    display: '-webkit-box',
                    WebkitLineClamp: 2,
                    WebkitBoxOrient: 'vertical',
                    overflow: 'hidden',
                  }}>
                    {article.title}
                  </div>
                  <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-3)', flexWrap: 'wrap' }}>
                    <span style={{
                      padding: '2px var(--space-2)',
                      borderRadius: 'var(--radius-sm)',
                      backgroundColor: `${color}20`,
                      color: color,
                      fontSize: 'var(--text-xs)',
                      fontFamily: 'var(--font-mono)',
                      fontWeight: 600,
                    }}>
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
                    <span style={{ color: 'var(--text-muted)', fontSize: 'var(--text-xs)' }}>
                      {formatTimeAgo(article.publishedAt)}
                    </span>
                  </div>
                </div>
              );
            })}
          </div>
        </div>

        <div>
          <h2 style={{ fontSize: 'var(--text-lg)', fontWeight: 600, color: 'var(--text-primary)', marginBottom: 'var(--space-4)' }}>
            Articles by Source
          </h2>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 'var(--space-3)' }}>
            {Object.entries(articlesBySource)
              .sort(([, a], [, b]) => b - a)
              .map(([source, count]) => {
                const color = SOURCE_COLORS[source] || '#888';
                const pct = (count / maxSourceCount) * 100;
                return (
                  <div key={source} style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-3)' }}>
                    <span style={{
                      fontSize: 'var(--text-xs)',
                      fontFamily: 'var(--font-mono)',
                      color: 'var(--text-secondary)',
                      minWidth: '140px',
                      flexShrink: 0,
                    }}>
                      {source}
                    </span>
                    <div style={{
                      flex: 1,
                      height: '20px',
                      backgroundColor: 'var(--bg-tertiary)',
                      borderRadius: 'var(--radius-sm)',
                      overflow: 'hidden',
                      position: 'relative',
                    }}>
                      <div style={{
                        height: '100%',
                        width: `${pct}%`,
                        backgroundColor: color,
                        borderRadius: 'var(--radius-sm)',
                        transition: 'width var(--transition-normal)',
                      }} />
                    </div>
                    <span style={{
                      fontSize: 'var(--text-xs)',
                      fontFamily: 'var(--font-mono)',
                      color: 'var(--text-muted)',
                      minWidth: '40px',
                      textAlign: 'right',
                    }}>
                      {count}
                    </span>
                  </div>
                );
              })}
          </div>
        </div>
      </div>
    </div>
  );
}

export default DashboardOverview;