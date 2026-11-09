import { useState, useEffect, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import apiClient from '../services/apiClient';
import LoadingSpinner from '../components/LoadingSpinner';

const SOURCE_COLORS = {
  EXPLOIT_DB: '#ff8b94',
  NVD: '#4ecdc4',
  NVD_GITHUB: '#95e1d3',
  GITHUB: '#a8e6cf',
  NUCLEI: '#fce38a',
  METASPLOIT: '#c9b6e4',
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

function PoCFeed() {
  const navigate = useNavigate();
  const [pocs, setPocs] = useState([]);
  const [totalCount, setTotalCount] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [source, setSource] = useState('');
  const [cveId, setCveId] = useState('');
  const [page, setPage] = useState(1);
  const [discovering, setDiscovering] = useState(false);
  const pageSize = 25;

  const fetchPocs = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);
      const params = { page, size: pageSize };
      if (source) params.source = source;
      if (cveId) params.cveId = cveId;
      const { data } = await apiClient.get('/api/pocs', params);
      setPocs(data.items || []);
      setTotalCount(data.totalCount || 0);
    } catch (err) {
      setError(err.message || 'Failed to fetch PoCs');
    } finally {
      setLoading(false);
    }
  }, [page, source, cveId]);

  useEffect(() => { fetchPocs(); }, [fetchPocs]);

  const handleDiscover = async () => {
    try {
      setDiscovering(true);
      await apiClient.post('/api/pocs/discover', {}, { timeout: 120000 });
      await fetchPocs();
    } catch (err) {
      setError(err.message || 'Discovery failed');
    } finally {
      setDiscovering(false);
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
            PoC Feed
          </h1>
          <p style={{ color: 'var(--text-secondary)', fontSize: 'var(--text-sm)', marginTop: 'var(--space-2)' }}>
            {totalCount} PoC references tracked · Link-only — PoC code is never downloaded or stored
          </p>
        </div>
        <button
          onClick={handleDiscover}
          disabled={discovering}
          style={{
            padding: 'var(--space-2) var(--space-4)',
            borderRadius: 'var(--radius-md)',
            border: '1px solid var(--border-primary)',
            backgroundColor: 'var(--bg-tertiary)',
            color: 'var(--accent-cyan)',
            cursor: discovering ? 'not-allowed' : 'pointer',
            fontSize: 'var(--text-sm)',
            fontFamily: 'var(--font-mono)',
            opacity: discovering ? 0.6 : 1,
          }}
        >
          {discovering ? '↻ Discovering...' : '↻ Discover PoCs'}
        </button>
      </div>

      <div style={{
        padding: 'var(--space-3) var(--space-4)',
        backgroundColor: 'rgba(255, 136, 0, 0.08)',
        borderRadius: 'var(--radius-md)',
        border: '1px solid rgba(255, 136, 0, 0.2)',
        marginBottom: 'var(--space-5)',
        display: 'flex',
        alignItems: 'center',
        gap: 'var(--space-3)',
      }}>
        <span style={{ color: '#ff8800', fontSize: 'var(--text-base)', fontWeight: 700 }}>⚠</span>
        <span style={{ color: 'var(--text-secondary)', fontSize: 'var(--text-sm)' }}>
          <strong>Unverified.</strong> Review in a sandbox. PoC links are discovered from public sources and not vetted for safety.
        </span>
      </div>

      <div style={{ display: 'flex', gap: 'var(--space-4)', marginBottom: 'var(--space-5)', flexWrap: 'wrap', alignItems: 'center' }}>
        <select
          value={source}
          onChange={(e) => { setSource(e.target.value); setPage(1); }}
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
          <option value="">All sources</option>
          <option value="EXPLOIT_DB">Exploit-DB</option>
          <option value="NVD">NVD</option>
          <option value="NVD_GITHUB">NVD (GitHub)</option>
          <option value="GITHUB">GitHub</option>
          <option value="NUCLEI">Nuclei</option>
          <option value="METASPLOIT">Metasploit</option>
        </select>

        <input
          type="text"
          value={cveId}
          onChange={(e) => { setCveId(e.target.value); setPage(1); }}
          placeholder="Filter by CVE ID..."
          style={{
            padding: 'var(--space-2) var(--space-3)',
            borderRadius: 'var(--radius-md)',
            border: '1px solid var(--border-primary)',
            backgroundColor: 'var(--bg-secondary)',
            color: 'var(--text-primary)',
            fontSize: 'var(--text-sm)',
            fontFamily: 'var(--font-mono)',
            width: '200px',
          }}
        />
      </div>

      {error && (
        <div style={{ padding: 'var(--space-4)', backgroundColor: 'rgba(255,107,107,0.1)', borderRadius: 'var(--radius-md)', color: '#ff6b6b', marginBottom: 'var(--space-4)' }}>
          {error}
        </div>
      )}

      {loading ? (
        <LoadingSpinner />
      ) : pocs.length === 0 ? (
        <div style={{ textAlign: 'center', padding: 'var(--space-8)', color: 'var(--text-muted)' }}>
          No PoC references found. Click "Discover PoCs" to search for PoC links across CVEs.
        </div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 'var(--space-3)' }}>
          {pocs.map((poc) => {
            const color = SOURCE_COLORS[poc.source] || '#888';
            return (
              <div
                key={poc.id}
                style={{
                  padding: 'var(--space-4)',
                  backgroundColor: 'var(--bg-secondary)',
                  borderRadius: 'var(--radius-md)',
                  border: '1px solid var(--border-primary)',
                  borderLeft: `3px solid ${color}`,
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 'var(--space-3)', marginBottom: 'var(--space-2)' }}>
                  <div style={{ flex: 1, minWidth: 0 }}>
                    <div style={{ color: 'var(--text-primary)', fontSize: 'var(--text-sm)', fontWeight: 600, marginBottom: 'var(--space-1)' }}>
                      {poc.title || poc.url}
                    </div>
                    <a
                      href={poc.url}
                      target="_blank"
                      rel="noopener noreferrer"
                      style={{ color: 'var(--accent-cyan)', fontSize: 'var(--text-xs)', textDecoration: 'none', display: 'block', wordBreak: 'break-all' }}
                    >
                      {poc.url} ↗
                    </a>
                  </div>
                </div>
                <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-3)', flexWrap: 'wrap' }}>
                  <span
                    role="button"
                    tabIndex={0}
                    onClick={() => navigate(`/cves/${poc.cveId}`)}
                    onKeyDown={(e) => { if (e.key === 'Enter') navigate(`/cves/${poc.cveId}`); }}
                    style={{
                      padding: '2px var(--space-2)',
                      borderRadius: 'var(--radius-sm)',
                      backgroundColor: 'rgba(0, 212, 255, 0.1)',
                      color: 'var(--accent-cyan)',
                      fontSize: 'var(--text-xs)',
                      fontFamily: 'var(--font-mono)',
                      fontWeight: 600,
                      cursor: 'pointer',
                    }}
                  >
                    {poc.cveId}
                  </span>
                  <span style={{
                    padding: '2px var(--space-2)',
                    borderRadius: 'var(--radius-sm)',
                    backgroundColor: `${color}20`,
                    color: color,
                    fontSize: 'var(--text-xs)',
                    fontFamily: 'var(--font-mono)',
                    fontWeight: 600,
                  }}>
                    {poc.source}
                  </span>
                  <span style={{ color: 'var(--text-muted)', fontSize: 'var(--text-xs)', fontFamily: 'var(--font-mono)' }}>
                    {formatTimeAgo(poc.firstSeen)}
                  </span>
                  {!poc.verified && (
                    <span style={{
                      padding: '2px var(--space-2)',
                      borderRadius: 'var(--radius-sm)',
                      backgroundColor: 'rgba(255, 136, 0, 0.1)',
                      color: '#ff8800',
                      fontSize: 'var(--text-xs)',
                      fontFamily: 'var(--font-mono)',
                    }}>
                      Unverified
                    </span>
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
    </div>
  );
}

export default PoCFeed;