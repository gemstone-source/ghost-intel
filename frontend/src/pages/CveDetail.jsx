import { useState, useEffect, useCallback } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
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

function CveDetail() {
  const { id } = useParams();
  const navigate = useNavigate();
  const [cve, setCve] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const fetchDetail = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);
      const { data } = await apiClient.get(`/api/cves/${id}`);
      setCve(data);
    } catch (err) {
      setError(err.message || 'Failed to fetch CVE detail');
    } finally {
      setLoading(false);
    }
  }, [id]);

  useEffect(() => { fetchDetail(); }, [fetchDetail]);

  if (loading) return <LoadingSpinner text="LOADING CVE DETAIL" />;

  if (error) {
    return (
      <div style={{ padding: 'var(--space-6)', maxWidth: '900px', margin: '0 auto' }}>
        <h1 className="page__title">CVE Detail</h1>
        <div className="card" style={{ borderColor: 'var(--accent-red)' }}>
          <p style={{ color: 'var(--accent-red)' }}>{error}</p>
          <button className="btn btn--primary" style={{ marginTop: 'var(--space-4)' }} onClick={fetchDetail}>Retry</button>
        </div>
      </div>
    );
  }

  if (!cve) {
    return (
      <div style={{ padding: 'var(--space-6)', maxWidth: '900px', margin: '0 auto' }}>
        <p style={{ color: 'var(--text-muted)' }}>CVE not found.</p>
        <button className="btn btn--primary" style={{ marginTop: 'var(--space-4)' }} onClick={() => navigate('/cves')}>Back to CVE Tracker</button>
      </div>
    );
  }

  const sevColor = SEVERITY_COLORS[cve.cvssSeverity] || '#888';
  const sevBg = SEVERITY_BG[cve.cvssSeverity] || 'transparent';

  return (
    <div style={{ padding: 'var(--space-6)', maxWidth: '900px', margin: '0 auto' }}>
      <button
        onClick={() => navigate('/cves')}
        style={{ background: 'none', border: 'none', color: 'var(--text-secondary)', cursor: 'pointer', fontSize: 'var(--text-sm)', marginBottom: 'var(--space-4)', fontFamily: 'var(--font-mono)' }}
      >
        ← Back to CVE Tracker
      </button>

      <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-3)', marginBottom: 'var(--space-5)', flexWrap: 'wrap' }}>
        <h1 style={{ fontSize: 'var(--text-2xl)', fontWeight: 700, color: 'var(--accent-cyan)', fontFamily: 'var(--font-mono)', margin: 0 }}>
          {cve.id}
        </h1>
        {cve.cvssSeverity && (
          <span style={{ padding: '4px var(--space-3)', borderRadius: 'var(--radius-sm)', backgroundColor: sevBg, color: sevColor, fontSize: 'var(--text-sm)', fontFamily: 'var(--font-mono)', fontWeight: 700 }}>
            {cve.cvssSeverity}
          </span>
        )}
        {cve.kevFlag && (
          <span style={{ padding: '4px var(--space-3)', borderRadius: 'var(--radius-sm)', backgroundColor: 'rgba(255,0,51,0.15)', color: '#ff0033', fontSize: 'var(--text-sm)', fontFamily: 'var(--font-mono)', fontWeight: 700 }}>
            KEV
          </span>
        )}
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(180px, 1fr))', gap: 'var(--space-4)', marginBottom: 'var(--space-6)' }}>
        <Metric label="CVSS Score" value={cve.cvssScore != null ? cve.cvssScore.toFixed(1) : '—'} />
        <Metric label="EPSS Score" value={cve.epssScore != null ? `${(cve.epssScore * 100).toFixed(2)}%` : '—'} />
        <Metric label="EPSS Percentile" value={cve.epssPercentile != null ? `${(cve.epssPercentile * 100).toFixed(1)}%` : '—'} />
        <Metric label="Published" value={cve.published ? new Date(cve.published).toLocaleDateString() : '—'} />
        <Metric label="First Seen" value={cve.firstSeen ? new Date(cve.firstSeen).toLocaleDateString() : '—'} />
        <Metric label="Last Enriched" value={cve.lastEnriched ? new Date(cve.lastEnriched).toLocaleDateString() : '—'} />
        {cve.kevFlag && (
          <>
            <Metric label="KEV Date Added" value={cve.kevDateAdded ? new Date(cve.kevDateAdded).toLocaleDateString() : '—'} />
            <Metric label="KEV Due Date" value={cve.kevDueDate ? new Date(cve.kevDueDate).toLocaleDateString() : '—'} />
          </>
        )}
      </div>

      {cve.description && (
        <div style={{ marginBottom: 'var(--space-6)' }}>
          <h2 style={{ fontSize: 'var(--text-lg)', fontWeight: 600, color: 'var(--text-primary)', marginBottom: 'var(--space-3)' }}>Description</h2>
          <div style={{ padding: 'var(--space-4)', backgroundColor: 'var(--bg-secondary)', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-primary)', color: 'var(--text-secondary)', fontSize: 'var(--text-sm)', lineHeight: 1.6 }}>
            {cve.description}
          </div>
        </div>
      )}

      <div style={{ marginBottom: 'var(--space-6)' }}>
        <h2 style={{ fontSize: 'var(--text-lg)', fontWeight: 600, color: 'var(--text-primary)', marginBottom: 'var(--space-3)' }}>
          Linked Articles ({cve.linkedArticles?.length || 0})
        </h2>
        {cve.linkedArticles && cve.linkedArticles.length > 0 ? (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 'var(--space-3)' }}>
            {cve.linkedArticles.map((article) => (
              <div
                key={article.id}
                role="button"
                tabIndex={0}
                onClick={() => navigate('/news')}
                onKeyDown={(e) => { if (e.key === 'Enter') navigate('/news'); }}
                style={{
                  padding: 'var(--space-3) var(--space-4)',
                  backgroundColor: 'var(--bg-secondary)',
                  borderRadius: 'var(--radius-md)',
                  border: '1px solid var(--border-primary)',
                  cursor: 'pointer',
                }}
              >
                <div style={{ color: 'var(--text-primary)', fontSize: 'var(--text-sm)', fontWeight: 600, marginBottom: 'var(--space-1)' }}>
                  {article.title}
                </div>
                <div style={{ display: 'flex', gap: 'var(--space-3)', alignItems: 'center' }}>
                  <span style={{ padding: '2px var(--space-2)', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-tertiary)', color: 'var(--text-muted)', fontSize: 'var(--text-xs)', fontFamily: 'var(--font-mono)' }}>
                    {article.source}
                  </span>
                  <a href={article.link} target="_blank" rel="noopener noreferrer" style={{ color: 'var(--accent-cyan)', fontSize: 'var(--text-xs)', textDecoration: 'none' }} onClick={(e) => e.stopPropagation()}>
                    View original ↗
                  </a>
                </div>
              </div>
            ))}
          </div>
        ) : (
          <p style={{ color: 'var(--text-muted)', fontSize: 'var(--text-sm)' }}>No linked articles.</p>
        )}
      </div>

      <div>
        <h2 style={{ fontSize: 'var(--text-lg)', fontWeight: 600, color: 'var(--text-primary)', marginBottom: 'var(--space-3)' }}>
          PoC Links ({cve.pocLinks?.length || 0})
        </h2>
        {cve.pocLinks && cve.pocLinks.length > 0 && (
          <div style={{
            padding: 'var(--space-3) var(--space-4)',
            backgroundColor: 'rgba(255, 136, 0, 0.08)',
            borderRadius: 'var(--radius-md)',
            border: '1px solid rgba(255, 136, 0, 0.2)',
            marginBottom: 'var(--space-4)',
            display: 'flex',
            alignItems: 'center',
            gap: 'var(--space-3)',
          }}>
            <span style={{ color: '#ff8800', fontSize: 'var(--text-base)', fontWeight: 700 }}>⚠</span>
            <span style={{ color: 'var(--text-secondary)', fontSize: 'var(--text-sm)' }}>
              <strong>Unverified.</strong> Review in a sandbox. PoC links are discovered from public sources and not vetted for safety.
            </span>
          </div>
        )}
        {cve.pocLinks && cve.pocLinks.length > 0 ? (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 'var(--space-3)' }}>
            {cve.pocLinks.map((poc) => (
              <div key={poc.id} style={{ padding: 'var(--space-3) var(--space-4)', backgroundColor: 'var(--bg-secondary)', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-primary)' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 'var(--space-3)' }}>
                  <span style={{ color: 'var(--text-primary)', fontSize: 'var(--text-sm)', fontWeight: 600 }}>
                    {poc.title}
                  </span>
                  <span style={{ padding: '2px var(--space-2)', borderRadius: 'var(--radius-sm)', backgroundColor: 'var(--bg-tertiary)', color: 'var(--text-muted)', fontSize: 'var(--text-xs)', fontFamily: 'var(--font-mono)' }}>
                    {poc.source}
                  </span>
                </div>
                <a href={poc.url} target="_blank" rel="noopener noreferrer" style={{ color: 'var(--accent-cyan)', fontSize: 'var(--text-xs)', textDecoration: 'none', display: 'block', marginTop: 'var(--space-1)' }}>
                  {poc.url} ↗
                </a>
              </div>
            ))}
          </div>
        ) : (
          <p style={{ color: 'var(--text-muted)', fontSize: 'var(--text-sm)' }}>No PoC links found. (Links only — PoC code is never downloaded or stored.)</p>
        )}
      </div>
    </div>
  );
}

function Metric({ label, value }) {
  return (
    <div style={{ padding: 'var(--space-3)', backgroundColor: 'var(--bg-secondary)', borderRadius: 'var(--radius-md)', border: '1px solid var(--border-primary)' }}>
      <div style={{ fontSize: 'var(--text-xs)', color: 'var(--text-muted)', fontFamily: 'var(--font-mono)', marginBottom: 'var(--space-1)' }}>{label}</div>
      <div style={{ fontSize: 'var(--text-base)', color: 'var(--text-primary)', fontWeight: 600 }}>{value}</div>
    </div>
  );
}

export default CveDetail;