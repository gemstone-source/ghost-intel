import { useState, useEffect, useRef } from 'react';
import apiClient from '../services/apiClient';
import LoadingSpinner from '../components/LoadingSpinner';
import ExploitBar from '../components/ExploitBar';
import ExploitSection from '../components/ExploitSection';
import { X, ArrowUpRight, WarningCircle, Copy, Check } from '../lib/icons';

function formatTimeAgo(timestamp) {
  if (!timestamp) return '';
  const now = new Date();
  const then = new Date(timestamp);
  const diffMin = Math.floor((now - then) / 60000);
  const diffHr = Math.floor(diffMin / 60);
  const diffDay = Math.floor(diffHr / 24);
  if (diffDay > 0) return `${diffDay}d ago`;
  if (diffHr > 0) return `${diffHr}h ago`;
  if (diffMin > 0) return `${diffMin}m ago`;
  return 'just now';
}

function NewsReader({ article, onClose }) {
  const [content, setContent] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [exploits, setExploits] = useState([]);
  const [exploitsLoading, setExploitsLoading] = useState(true);
  const [exploitsExpanded, setExploitsExpanded] = useState(false);
  const contentRef = useRef(null);

  useEffect(() => {
    if (!content || !contentRef.current) return;
    const pre = contentRef.current.querySelector('pre');
    if (!pre) return;

    const existing = pre.previousElementSibling;
    if (existing && existing.classList.contains('payload-copy-bar')) return;

    const bar = document.createElement('div');
    bar.className = 'payload-copy-bar';
    bar.style.cssText = 'display:flex;align-items:center;justify-content:space-between;margin:var(--space-3) 0 var(--space-2);padding:var(--space-2) var(--space-3);background:var(--bg-secondary);border:1px solid var(--border-primary);border-radius:var(--radius-sm);';

    const label = document.createElement('span');
    label.textContent = 'Exploit Payload';
    label.style.cssText = 'color:var(--accent-green,#00ff41);font-family:var(--font-mono);font-size:var(--text-xs);font-weight:700;text-transform:uppercase;letter-spacing:0.05em;';

    const btn = document.createElement('button');
    btn.style.cssText = 'display:inline-flex;align-items:center;gap:6px;padding:4px var(--space-2);background:transparent;border:1px solid var(--border-primary);border-radius:var(--radius-sm);color:var(--text-secondary);cursor:pointer;font-family:var(--font-mono);font-size:var(--text-xs);transition:all 0.15s;';
    btn.innerHTML = '<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="8" y="8" width="12" height="12" rx="2"/><path d="M16 8 V6 a2 2 0 0 0 -2 -2 H6 a2 2 0 0 0 -2 2 V14 a2 2 0 0 0 2 2 H8"/></svg> Copy';

    btn.onmouseenter = () => { btn.style.borderColor = 'var(--accent-green,#00ff41)'; btn.style.color = 'var(--accent-green,#00ff41)'; };
    btn.onmouseleave = () => { btn.style.borderColor = 'var(--border-primary)'; btn.style.color = 'var(--text-secondary)'; };

    btn.onclick = async () => {
      try {
        await navigator.clipboard.writeText(pre.textContent);
        btn.innerHTML = '<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M5 12 L10 17 L19 7"/></svg> Copied!';
        btn.style.color = 'var(--accent-green,#00ff41)';
        btn.style.borderColor = 'var(--accent-green,#00ff41)';
        setTimeout(() => {
          btn.innerHTML = '<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="8" y="8" width="12" height="12" rx="2"/><path d="M16 8 V6 a2 2 0 0 0 -2 -2 H6 a2 2 0 0 0 -2 2 V14 a2 2 0 0 0 2 2 H8"/></svg> Copy';
          btn.style.color = 'var(--text-secondary)';
          btn.style.borderColor = 'var(--border-primary)';
        }, 2000);
      } catch {}
    };

    bar.appendChild(label);
    bar.appendChild(btn);
    pre.parentNode.insertBefore(bar, pre);
  }, [content]);

  useEffect(() => {
    let cancelled = false;
    const controller = new AbortController();

    async function load() {
      try {
        setLoading(true);
        setError(null);
        const { data } = await apiClient.get(`/api/news/${article.id}/content`, { _t: Date.now() });
        if (!cancelled) setContent(data);
      } catch (err) {
        if (!cancelled) setError(err.message || 'Failed to load article');
      } finally {
        if (!cancelled) setLoading(false);
      }
    }
    load();

    const onKey = (e) => {
      if (e.key === 'Escape') onClose();
    };
    document.addEventListener('keydown', onKey);
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';

    return () => {
      cancelled = true;
      controller.abort();
      document.removeEventListener('keydown', onKey);
      document.body.style.overflow = prevOverflow;
    };
  }, [article.id, onClose]);

  useEffect(() => {
    let cancelled = false;
    async function fetchExploits() {
      try {
        setExploitsLoading(true);
        const { data } = await apiClient.get(`/api/news/${article.id}/exploits`);
        if (!cancelled) {
          setExploits(data || []);
        }
      } catch {
        if (!cancelled) setExploits([]);
      } finally {
        if (!cancelled) setExploitsLoading(false);
      }
    }
    fetchExploits();
    return () => { cancelled = true; };
  }, [article.id]);

  const sourceColor = article.sourceColor || '#00ff41';
  const title = content?.title || article.title;
  const ok = content?.ok === true;
  const showFallback = content && !ok;

  return (
    <div
      className="news-reader__overlay"
      onClick={onClose}
      style={{
        position: 'fixed',
        inset: 0,
        zIndex: 1000,
        backgroundColor: 'rgba(0, 0, 0, 0.85)',
        display: 'flex',
        justifyContent: 'center',
        alignItems: 'flex-start',
        overflowY: 'auto',
        padding: 'var(--space-6)',
        backdropFilter: 'blur(2px)',
      }}
    >
      <div
        className="news-reader"
        onClick={(e) => e.stopPropagation()}
        style={{
          backgroundColor: 'var(--bg-primary)',
          border: `1px solid var(--border-primary)`,
          borderTop: `2px solid ${sourceColor}`,
          borderRadius: 'var(--radius-lg)',
          width: '100%',
          maxWidth: '820px',
          margin: 'auto',
          boxShadow: `0 0 40px rgba(0, 0, 0, 0.8), 0 0 12px ${sourceColor}33`,
          position: 'relative',
        }}
      >
        {/* Close button */}
        <button
          onClick={onClose}
          aria-label="Close article reader"
          style={{
            position: 'absolute',
            top: 'var(--space-3)',
            right: 'var(--space-3)',
            background: 'var(--bg-secondary)',
            border: '1px solid var(--border-primary)',
            borderRadius: 'var(--radius-md)',
            color: 'var(--text-secondary)',
            cursor: 'pointer',
            padding: 'var(--space-2)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            zIndex: 2,
            transition: 'all var(--transition-fast)',
          }}
          onMouseEnter={(e) => {
            e.currentTarget.style.color = 'var(--accent-red)';
            e.currentTarget.style.borderColor = 'var(--accent-red)';
          }}
          onMouseLeave={(e) => {
            e.currentTarget.style.color = 'var(--text-secondary)';
            e.currentTarget.style.borderColor = 'var(--border-primary)';
          }}
        >
          <X size={18} weight="bold" />
        </button>

        {/* Header */}
        <div
          style={{
            padding: 'var(--space-6) var(--space-6) var(--space-4)',
            borderBottom: '1px solid var(--border-secondary)',
          }}
        >
          <div
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: 'var(--space-3)',
              marginBottom: 'var(--space-3)',
              flexWrap: 'wrap',
            }}
          >
            <span
              style={{
                padding: '2px var(--space-2)',
                borderRadius: 'var(--radius-sm)',
                backgroundColor: `${sourceColor}20`,
                color: sourceColor,
                fontSize: 'var(--text-xs)',
                fontFamily: 'var(--font-mono)',
                fontWeight: 600,
              }}
            >
              {article.source}
            </span>
            <span style={{ color: 'var(--text-muted)', fontSize: 'var(--text-xs)', fontFamily: 'var(--font-mono)' }}>
              {formatTimeAgo(article.publishedAt)}
            </span>
            {article.author && (
              <span style={{ color: 'var(--text-muted)', fontSize: 'var(--text-xs)' }}>
                · {article.author}
              </span>
            )}
          </div>

          <h1
            className="neon-text"
            style={{
              fontFamily: 'var(--font-mono)',
              fontSize: 'var(--text-2xl)',
              fontWeight: 700,
              color: 'var(--text-primary)',
              lineHeight: 1.3,
              margin: 0,
              paddingRight: 'var(--space-8)',
            }}
          >
            {title}
          </h1>

          {article.categories && article.categories.length > 0 && (
            <div style={{ display: 'flex', gap: 'var(--space-1)', flexWrap: 'wrap', marginTop: 'var(--space-3)' }}>
              {article.categories.slice(0, 6).map((cat, i) => (
                <span
                  key={i}
                  style={{
                    padding: '1px var(--space-2)',
                    borderRadius: 'var(--radius-sm)',
                    backgroundColor: 'var(--bg-tertiary)',
                    color: 'var(--text-muted)',
                    fontSize: '10px',
                    fontFamily: 'var(--font-mono)',
                  }}
                >
                  {cat}
                </span>
              ))}
            </div>
          )}
        </div>

        {/* Body */}
        <div style={{ padding: 'var(--space-6)' }}>
          {loading ? (
            <LoadingSpinner />
          ) : error ? (
            <div>
              <div
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: 'var(--space-2)',
                  padding: 'var(--space-3) var(--space-4)',
                  backgroundColor: 'rgba(255, 51, 51, 0.08)',
                  border: '1px solid var(--accent-red)',
                  borderRadius: 'var(--radius-md)',
                  marginBottom: 'var(--space-4)',
                  color: 'var(--accent-red)',
                  fontSize: 'var(--text-sm)',
                }}
              >
                <WarningCircle size={16} weight="fill" />
                <span>{error}</span>
              </div>
              {article.description && (
                <p style={{ color: 'var(--text-secondary)', lineHeight: 1.7, marginBottom: 'var(--space-4)' }}>
                  {article.description}
                </p>
              )}
              <a
                href={article.link}
                target="_blank"
                rel="noopener noreferrer"
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: 'var(--space-1)',
                  color: 'var(--accent-cyan)',
                  fontFamily: 'var(--font-mono)',
                  fontSize: 'var(--text-sm)',
                  textDecoration: 'none',
                }}
              >
                Open original article
                <ArrowUpRight size={14} weight="bold" />
              </a>
            </div>
          ) : (
            <>
              <ExploitBar
                exploits={exploits}
                loading={exploitsLoading}
                onExpand={() => {
                  setExploitsExpanded(true);
                  setTimeout(() => {
                    document.getElementById('exploit-section')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
                  }, 100);
                }}
              />

              {showFallback && (
                <div
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: 'var(--space-2)',
                    padding: 'var(--space-3) var(--space-4)',
                    backgroundColor: 'rgba(255, 212, 0, 0.08)',
                    border: '1px solid var(--accent-amber)',
                    borderRadius: 'var(--radius-md)',
                    marginBottom: 'var(--space-4)',
                    color: 'var(--accent-amber)',
                    fontSize: 'var(--text-sm)',
                  }}
                >
                  <WarningCircle size={16} weight="fill" />
                  <span>
                    Full extraction unavailable — showing summary.{' '}
                    <a
                      href={article.link}
                      target="_blank"
                      rel="noopener noreferrer"
                      style={{ color: 'var(--accent-amber)', textDecoration: 'underline' }}
                    >
                      Open original ↗
                    </a>
                  </span>
                </div>
              )}

              <div
                className="news-reader__content"
                ref={contentRef}
                dangerouslySetInnerHTML={{ __html: content?.contentHtml || '' }}
              />

              <ExploitSection
                exploits={exploits}
                expanded={exploitsExpanded}
                onToggle={() => setExploitsExpanded(!exploitsExpanded)}
              />

              {/* Footer: origin link (subtle, optional) */}
              <div
                style={{
                  marginTop: 'var(--space-8)',
                  paddingTop: 'var(--space-4)',
                  borderTop: '1px solid var(--border-secondary)',
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  flexWrap: 'wrap',
                  gap: 'var(--space-3)',
                }}
              >
                <span style={{ color: 'var(--text-muted)', fontSize: 'var(--text-xs)', fontFamily: 'var(--font-mono)' }}>
                  Source: {article.source}
                </span>
                <a
                  href={article.link}
                  target="_blank"
                  rel="noopener noreferrer"
                  style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 'var(--space-1)',
                    color: 'var(--text-muted)',
                    fontSize: 'var(--text-xs)',
                    fontFamily: 'var(--font-mono)',
                    textDecoration: 'none',
                    transition: 'color var(--transition-fast)',
                  }}
                  onMouseEnter={(e) => { e.currentTarget.style.color = 'var(--accent-cyan)'; }}
                  onMouseLeave={(e) => { e.currentTarget.style.color = 'var(--text-muted)'; }}
                >
                  View original on {article.source}
                  <ArrowUpRight size={14} weight="bold" />
                </a>
              </div>
            </>
          )}
        </div>
      </div>
    </div>
  );
}

export default NewsReader;