import { useState, useRef, useEffect } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { CaretLeft, CaretRight, Palette, Check } from '../lib/icons';
import { useTheme } from '../context/ThemeContext';

function Sidebar({ items, collapsed, onToggle, isMobile }) {
  const location = useLocation();
  const navigate = useNavigate();
  const { theme, setTheme, themes } = useTheme();
  const [themeMenuOpen, setThemeMenuOpen] = useState(false);
  const themeMenuRef = useRef(null);
  const themeButtonRef = useRef(null);

  const isActive = (path) => {
    if (path === '/') return location.pathname === '/';
    return location.pathname.startsWith(path);
  };

  // Close theme menu on Escape
  useEffect(() => {
    if (!themeMenuOpen) return;

    const handleKeyDown = (e) => {
      if (e.key === 'Escape') {
        setThemeMenuOpen(false);
        themeButtonRef.current?.focus();
      }
    };

    document.addEventListener('keydown', handleKeyDown);
    return () => document.removeEventListener('keydown', handleKeyDown);
  }, [themeMenuOpen]);

  // Focus first theme option when menu opens
  useEffect(() => {
    if (themeMenuOpen && themeMenuRef.current) {
      const firstButton = themeMenuRef.current.querySelector('button');
      firstButton?.focus();
    }
  }, [themeMenuOpen]);

  return (
    <aside
      className="sidebar"
      role="navigation"
      aria-label="Sidebar navigation"
      style={{
        gridArea: 'sidebar',
        display: 'flex',
        flexDirection: 'column',
        backgroundColor: 'var(--bg-secondary)',
        borderRight: '1px solid var(--border-primary)',
        overflow: 'hidden',
        transition: 'width var(--transition-normal)',
        width: collapsed ? 'var(--sidebar-collapsed-width)' : 'var(--sidebar-width)',
      }}
    >
      <div
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: collapsed ? 'center' : 'space-between',
          padding: 'var(--space-4)',
          borderBottom: '1px solid var(--border-primary)',
          height: 'var(--header-height)',
          minHeight: 'var(--header-height)',
        }}
      >
        {!collapsed && (
          <span
            className="neon-text"
            style={{
              fontFamily: 'var(--font-mono)',
              fontSize: 'var(--text-sm)',
              fontWeight: 700,
              color: 'var(--accent-cyan)',
              letterSpacing: '0.15em',
              whiteSpace: 'nowrap',
            }}
          >
            Ghost
          </span>
        )}
        <button
          onClick={onToggle}
          aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          aria-expanded={!collapsed}
          style={{
            background: 'none',
            border: 'none',
            color: 'var(--text-secondary)',
            cursor: 'pointer',
            padding: 'var(--space-1)',
            lineHeight: 1,
            display: 'flex',
            alignItems: 'center',
            borderRadius: 'var(--radius-sm)',
            transition: 'color var(--transition-fast)',
          }}
          title={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
        >
          {collapsed ? <CaretRight size={18} weight="bold" /> : <CaretLeft size={18} weight="bold" />}
        </button>
      </div>

      <nav
        aria-label="Primary navigation"
        style={{
          flex: 1,
          display: 'flex',
          flexDirection: 'column',
          padding: 'var(--space-2) 0',
          overflowY: 'auto',
        }}
      >
        {items.map((item) => {
          const active = isActive(item.path);
          const Icon = item.icon;
          return (
            <button
              key={item.path}
              onClick={() => navigate(item.path)}
              title={collapsed ? item.label : undefined}
              aria-current={active ? 'page' : undefined}
              aria-label={collapsed ? item.label : undefined}
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: 'var(--space-3)',
                padding: collapsed
                  ? 'var(--space-3) var(--space-2)'
                  : 'var(--space-3) var(--space-4)',
                margin: '1px var(--space-2)',
                border: 'none',
                borderRadius: 'var(--radius-md)',
                cursor: 'pointer',
                fontSize: 'var(--text-sm)',
                fontFamily: 'var(--font-sans)',
                fontWeight: active ? 600 : 400,
                color: active ? 'var(--accent-cyan)' : 'var(--text-secondary)',
                backgroundColor: active ? 'var(--bg-hover)' : 'transparent',
                borderLeft: active ? '3px solid var(--accent-cyan)' : '3px solid transparent',
                boxShadow: active ? 'inset 0 0 12px var(--accent-cyan-glow)' : 'none',
                transition: 'all var(--transition-fast)',
                justifyContent: collapsed ? 'center' : 'flex-start',
                whiteSpace: 'nowrap',
                overflow: 'hidden',
                width: collapsed ? '100%' : 'auto',
              }}
            >
              {Icon ? (
                <Icon
                  size={18}
                  weight={active ? 'fill' : 'regular'}
                  style={{ flexShrink: 0, color: active ? 'var(--accent-cyan)' : 'inherit' }}
                  aria-hidden="true"
                />
              ) : null}
              {!collapsed && <span>{item.label}</span>}
            </button>
          );
        })}
      </nav>

      <div
        style={{
          padding: 'var(--space-3) var(--space-4)',
          borderTop: '1px solid var(--border-primary)',
          fontSize: 'var(--text-xs)',
          fontFamily: 'var(--font-mono)',
          color: 'var(--text-muted)',
          position: 'relative',
        }}
      >
        <button
          ref={themeButtonRef}
          onClick={() => setThemeMenuOpen(!themeMenuOpen)}
          aria-label="Switch theme"
          aria-haspopup="menu"
          aria-expanded={themeMenuOpen}
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: 'var(--space-2)',
            width: '100%',
            padding: 'var(--space-2) var(--space-3)',
            background: 'var(--bg-input)',
            border: '1px solid var(--border-primary)',
            borderRadius: 'var(--radius-md)',
            color: 'var(--text-secondary)',
            cursor: 'pointer',
            fontSize: 'var(--text-xs)',
            fontFamily: 'var(--font-mono)',
            transition: 'all var(--transition-fast)',
            justifyContent: collapsed ? 'center' : 'space-between',
          }}
          title="Switch theme"
        >
          <span style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-2)' }}>
            <Palette size={14} aria-hidden="true" />
            {!collapsed && <span>Theme</span>}
          </span>
          {!collapsed && (
            <span style={{ color: 'var(--accent-cyan)', fontSize: 'var(--text-xs)' }}>
              {themes.find((t) => t.id === theme)?.label.split(' ')[0] || 'Default'}
            </span>
          )}
        </button>

        {themeMenuOpen && (
          <>
            {/* Backdrop */}
            <div
              onClick={() => setThemeMenuOpen(false)}
              aria-hidden="true"
              style={{
                position: 'fixed',
                top: 0,
                left: 0,
                right: 0,
                bottom: 0,
                zIndex: 9998,
              }}
            />
            {/* Theme menu */}
            <div
              ref={themeMenuRef}
              role="menu"
              aria-label="Theme selection"
              style={{
                position: 'absolute',
                bottom: '100%',
                left: 'var(--space-2)',
                right: 'var(--space-2)',
                backgroundColor: 'var(--bg-panel)',
                border: '1px solid var(--border-primary)',
                borderRadius: 'var(--radius-md)',
                boxShadow: 'var(--shadow-lg)',
                zIndex: 9999,
                overflow: 'hidden',
                marginBottom: '2px',
              }}
            >
              {themes.map((t) => (
                <button
                  key={t.id}
                  role="menuitem"
                  aria-checked={theme === t.id}
                  onClick={() => {
                    setTheme(t.id);
                    setThemeMenuOpen(false);
                    themeButtonRef.current?.focus();
                  }}
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: 'var(--space-3)',
                    width: '100%',
                    padding: 'var(--space-3) var(--space-4)',
                    background: theme === t.id ? 'var(--bg-hover)' : 'none',
                    border: 'none',
                    borderBottom: '1px solid var(--border-secondary)',
                    color: theme === t.id ? 'var(--accent-cyan)' : 'var(--text-primary)',
                    cursor: 'pointer',
                    fontSize: 'var(--text-sm)',
                    fontFamily: 'var(--font-sans)',
                    textAlign: 'left',
                    transition: 'background var(--transition-fast)',
                  }}
                >
                  <span
                    aria-hidden="true"
                    style={{
                      width: '12px',
                      height: '12px',
                      borderRadius: 'var(--radius-full)',
                      background:
                        t.id === 'cyberpunk' ? '#00ff41' :
                        t.id === 'dark' ? '#e60000' :
                        '#e60000',
                      border: t.id === 'light' ? '1px solid #d0d0d0' : 'none',
                      flexShrink: 0,
                    }}
                  />
                  <span style={{ flex: 1, display: 'flex', flexDirection: 'column' }}>
                    <span style={{ fontWeight: theme === t.id ? 600 : 400 }}>{t.label}</span>
                    <span style={{ fontSize: 'var(--text-xs)', color: 'var(--text-muted)' }}>
                      {t.description}
                    </span>
                  </span>
                  {theme === t.id && <Check size={14} style={{ color: 'var(--accent-cyan)' }} aria-hidden="true" />}
                </button>
              ))}
            </div>
          </>
        )}

        {!collapsed && (
          <div style={{ textAlign: 'center', marginTop: 'var(--space-2)' }}>
            v1.0.0
          </div>
        )}
      </div>
    </aside>
  );
}

export default Sidebar;