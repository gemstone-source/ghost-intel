import { useState, useEffect, useCallback } from 'react';
import apiClient from '../services/apiClient';
import LoadingSpinner from '../components/LoadingSpinner';
import NewsReader from '../components/NewsReader';
import { Bell, Check, ArrowUpRight } from '../lib/icons';

const TYPE_COLORS = {
  WATCHLIST_MATCH: '#4ecdc4',

  TEST: '#a8e6cf',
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

function Alerts() {
  const [alerts, setAlerts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [typeFilter, setTypeFilter] = useState('');
  const [unacknowledgedOnly, setUnacknowledgedOnly] = useState(false);
  const [testing, setTesting] = useState(false);
  const [acknowledgingAll, setAcknowledgingAll] = useState(false);
  const [selectedArticle, setSelectedArticle] = useState(null);

  const fetchAlerts = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);
      const params = {};
      if (typeFilter) params.type = typeFilter;
      if (unacknowledgedOnly) params.unacknowledgedOnly = true;
      const { data } = await apiClient.get('/api/alerts', params);
      setAlerts(data || []);
    } catch (err) {
      setError(err.message || 'Failed to fetch alerts');
    } finally {
      setLoading(false);
    }
  }, [typeFilter, unacknowledgedOnly]);

  useEffect(() => { fetchAlerts(); }, [fetchAlerts]);

  const handleAcknowledge = async (id) => {
    try {
      await apiClient.post(`/api/alerts/${id}/acknowledge`);
      setAlerts((prev) => prev.map((a) => a.id === id ? { ...a, acknowledged: true } : a));
    } catch (err) {
      setError(err.message || 'Failed to acknowledge alert');
    }
  };

  const handleAcknowledgeAll = async () => {
    try {
      setAcknowledgingAll(true);
      await apiClient.post('/api/alerts/acknowledge-all');
      setAlerts((prev) => prev.map((a) => ({ ...a, acknowledged: true })));
    } catch (err) {
      setError(err.message || 'Failed to acknowledge all alerts');
    } finally {
      setAcknowledgingAll(false);
    }
  };

  const handleTestAlert = async () => {
    try {
      setTesting(true);
      const { data } = await apiClient.post('/api/alerts/test');
      if (data && data.fired) {
        await fetchAlerts();
      } else {
        setError('Test alert was not fired (alerts may be disabled or deduplicated)');
      }
    } catch (err) {
      setError(err.message || 'Failed to send test alert');
    } finally {
      setTesting(false);
    }
  };

  const handleAlertClick = async (alert) => {
    if (alert.entityType !== 'ARTICLE' || !alert.entityId) return;
    try {
      const { data } = await apiClient.get(`/api/news/${alert.entityId}`);
      setSelectedArticle(data);
    } catch {
      setError('Failed to load article');
    }
  };

  const btnStyle = {
    padding: 'var(--space-2) var(--space-4)',
    borderRadius: 'var(--radius-md)',
    border: '1px solid var(--border-primary)',
    backgroundColor: 'var(--bg-tertiary)',
    color: 'var(--accent-cyan)',
    cursor: 'pointer',
    fontSize: 'var(--text-sm)',
    fontFamily: 'var(--font-mono)',
  };

  const unackCount = alerts.filter((a) => !a.acknowledged).length;

  return (
    <div style={{ padding: 'var(--space-6)', maxWidth: '1000px', margin: '0 auto' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 'var(--space-2)', flexWrap: 'wrap', gap: 'var(--space-3)' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-3)' }}>
          <Bell size={24} style={{ color: 'var(--accent-cyan)' }} />
          <h1 style={{ fontSize: 'var(--text-2xl)', fontWeight: 700, color: 'var(--text-primary)', margin: 0 }}>
            Alerts
          </h1>
        </div>
        <div style={{ display: 'flex', gap: 'var(--space-2)' }}>
          <button
            onClick={handleTestAlert}
            disabled={testing}
            style={{ ...btnStyle, opacity: testing ? 0.6 : 1, cursor: testing ? 'not-allowed' : 'pointer' }}
          >
            {testing ? 'Sending...' : 'Send Test Alert'}
          </button>
          <button
            onClick={handleAcknowledgeAll}
            disabled={acknowledgingAll || unackCount === 0}
            style={{
              ...btnStyle,
              color: 'var(--accent-green)',
              opacity: acknowledgingAll || unackCount === 0 ? 0.5 : 1,
              cursor: acknowledgingAll || unackCount === 0 ? 'not-allowed' : 'pointer',
            }}
          >
            {acknowledgingAll ? 'Acknowledging...' : `Ack All (${unackCount})`}
          </button>
        </div>
      </div>
      <p style={{ color: 'var(--text-secondary)', fontSize: 'var(--text-sm)', marginBottom: 'var(--space-5)' }}>
        Alert history for watchlist keyword matches in security news articles.
      </p>

      {error && (
        <div style={{ padding: 'var(--space-4)', backgroundColor: 'rgba(255,107,107,0.1)', borderRadius: 'var(--radius-md)', color: '#ff6b6b', marginBottom: 'var(--space-4)' }}>
          {error}
        </div>
      )}

      <div style={{ display: 'flex', gap: 'var(--space-4)', marginBottom: 'var(--space-5)', flexWrap: 'wrap', alignItems: 'center' }}>
        <select
          value={typeFilter}
          onChange={(e) => setTypeFilter(e.target.value)}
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
          <option value="">All types</option>
          <option value="WATCHLIST_MATCH">Watchlist Match</option>

          <option value="TEST">Test</option>
        </select>
        <label style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-2)', cursor: 'pointer', fontSize: 'var(--text-sm)', fontFamily: 'var(--font-mono)', color: 'var(--text-secondary)' }}>
          <input type="checkbox" checked={unacknowledgedOnly} onChange={(e) => setUnacknowledgedOnly(e.target.checked)} />
          Unacknowledged only
        </label>
      </div>

      {loading ? (
        <LoadingSpinner />
      ) : alerts.length === 0 ? (
        <div style={{ textAlign: 'center', padding: 'var(--space-8)', color: 'var(--text-muted)' }}>
          No alerts yet. Alerts fire automatically when watchlist keywords match new articles.
        </div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 'var(--space-3)' }}>
          {alerts.map((alert) => {
            const color = TYPE_COLORS[alert.type] || '#888';
            const hasArticle = alert.entityType === 'ARTICLE' && alert.entityId;
            return (
              <div
                key={alert.id}
                role={hasArticle ? 'button' : undefined}
                tabIndex={hasArticle ? 0 : undefined}
                onClick={hasArticle ? () => handleAlertClick(alert) : undefined}
                onKeyDown={hasArticle ? (e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); handleAlertClick(alert); } } : undefined}
                style={{
                  padding: 'var(--space-4)',
                  backgroundColor: alert.acknowledged ? 'var(--bg-secondary)' : 'var(--bg-tertiary)',
                  borderRadius: 'var(--radius-md)',
                  border: '1px solid var(--border-primary)',
                  borderLeft: `3px solid ${color}`,
                  opacity: alert.acknowledged ? 0.7 : 1,
                  cursor: hasArticle ? 'pointer' : 'default',
                  transition: 'all var(--transition-fast)',
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 'var(--space-3)' }}>
                  <div style={{ flex: 1, minWidth: 0 }}>
                    <div style={{
                      color: 'var(--text-primary)',
                      fontSize: 'var(--text-base)',
                      fontWeight: 600,
                      marginBottom: 'var(--space-1)',
                      lineHeight: 1.4,
                    }}>
                      {alert.title}
                    </div>
                    {alert.message && (
                      <p style={{
                        color: 'var(--text-secondary)',
                        fontSize: 'var(--text-sm)',
                        margin: 0,
                        marginBottom: 'var(--space-2)',
                        lineHeight: 1.5,
                        whiteSpace: 'pre-wrap',
                        display: '-webkit-box',
                        WebkitLineClamp: 3,
                        WebkitBoxOrient: 'vertical',
                        overflow: 'hidden',
                      }}>
                        {alert.message}
                      </p>
                    )}
                  </div>
                  {!alert.acknowledged && (
                    <button
                      onClick={() => handleAcknowledge(alert.id)}
                      style={{
                        ...btnStyle,
                        padding: 'var(--space-1) var(--space-3)',
                        fontSize: 'var(--text-xs)',
                        color: 'var(--accent-green)',
                        display: 'flex',
                        alignItems: 'center',
                        gap: 'var(--space-1)',
                        flexShrink: 0,
                      }}
                    >
                      <Check size={12} /> Ack
                    </button>
                  )}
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
                    {alert.type}
                  </span>
                  {alert.acknowledged && (
                    <span style={{
                      padding: '2px var(--space-2)',
                      borderRadius: 'var(--radius-sm)',
                      backgroundColor: 'rgba(78,205,196,0.15)',
                      color: '#4ecdc4',
                      fontSize: 'var(--text-xs)',
                      fontFamily: 'var(--font-mono)',
                      fontWeight: 600,
                    }}>
                      Acknowledged
                    </span>
                  )}
                  {alert.channelsSent && (
                    <span style={{
                      padding: '2px var(--space-2)',
                      borderRadius: 'var(--radius-sm)',
                      backgroundColor: 'var(--bg-tertiary)',
                      color: 'var(--text-muted)',
                      fontSize: 'var(--text-xs)',
                      fontFamily: 'var(--font-mono)',
                    }}>
                      via {alert.channelsSent}
                    </span>
                  )}
                  <span style={{ color: 'var(--text-muted)', fontSize: 'var(--text-xs)' }}>
                    {formatTimeAgo(alert.createdAt)}
                  </span>
                  {hasArticle && (
                    <span style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: '2px',
                      marginLeft: 'auto',
                      color: 'var(--accent-cyan)',
                      fontSize: 'var(--text-xs)',
                      fontFamily: 'var(--font-mono)',
                    }}>
                      View article <ArrowUpRight size={12} weight="bold" />
                    </span>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}

      {selectedArticle && (
        <NewsReader article={selectedArticle} onClose={() => setSelectedArticle(null)} />
      )}
    </div>
  );
}

export default Alerts;