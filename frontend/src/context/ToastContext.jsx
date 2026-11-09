import { createContext, useContext, useState, useCallback, useRef } from 'react';
import { X, Check, WarningCircle, Info } from '../lib/icons';

const ToastContext = createContext(null);

const ICON_MAP = {
  success: Check,
  error: WarningCircle,
  info: Info,
  warning: WarningCircle,
};

const COLOR_MAP = {
  success: {
    bg: 'rgba(0, 184, 83, 0.12)',
    border: 'var(--accent-green)',
    color: 'var(--accent-green)',
  },
  error: {
    bg: 'rgba(255, 51, 51, 0.12)',
    border: 'var(--accent-red)',
    color: 'var(--accent-red)',
  },
  info: {
    bg: 'var(--accent-cyan-a10)',
    border: 'var(--accent-cyan)',
    color: 'var(--accent-cyan)',
  },
  warning: {
    bg: 'rgba(255, 212, 0, 0.12)',
    border: 'var(--accent-amber)',
    color: 'var(--accent-amber)',
  },
};

/**
 * Toast provider that manages notification state.
 * Wraps the app and provides `addToast` via context.
 */
export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([]);
  const idRef = useRef(0);

  const removeToast = useCallback((id) => {
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, []);

  const addToast = useCallback(({ type = 'info', message, duration = 4000 }) => {
    const id = ++idRef.current;
    setToasts((prev) => [...prev, { id, type, message, duration }]);
    if (duration > 0) {
      setTimeout(() => removeToast(id), duration);
    }
    return id;
  }, [removeToast]);

  return (
    <ToastContext.Provider value={{ addToast, removeToast }}>
      {children}
      <div
        role="region"
        aria-label="Notifications"
        aria-live="polite"
        style={{
          position: 'fixed',
          bottom: 'var(--space-6)',
          right: 'var(--space-6)',
          zIndex: 10000,
          display: 'flex',
          flexDirection: 'column',
          gap: 'var(--space-3)',
          pointerEvents: 'none',
          maxWidth: '380px',
        }}
      >
        {toasts.map((toast) => {
          const colors = COLOR_MAP[toast.type] || COLOR_MAP.info;
          const Icon = ICON_MAP[toast.type] || ICON_MAP.info;
          return (
            <div
              key={toast.id}
              role="alert"
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: 'var(--space-3)',
                padding: 'var(--space-3) var(--space-4)',
                backgroundColor: colors.bg,
                border: `1px solid ${colors.border}`,
                borderRadius: 'var(--radius-md)',
                color: colors.color,
                fontSize: 'var(--text-sm)',
                fontFamily: 'var(--font-sans)',
                boxShadow: 'var(--shadow-md)',
                pointerEvents: 'auto',
                animation: 'slideInRight 0.25s ease-out',
                width: '100%',
              }}
            >
              <Icon size={16} weight="fill" style={{ flexShrink: 0 }} aria-hidden="true" />
              <span style={{ flex: 1, lineHeight: 1.4 }}>{toast.message}</span>
              <button
                onClick={() => removeToast(toast.id)}
                aria-label="Dismiss notification"
                style={{
                  background: 'none',
                  border: 'none',
                  color: 'inherit',
                  cursor: 'pointer',
                  padding: '2px',
                  display: 'flex',
                  alignItems: 'center',
                  opacity: 0.7,
                  flexShrink: 0,
                }}
              >
                <X size={14} />
              </button>
            </div>
          );
        })}
      </div>
    </ToastContext.Provider>
  );
}

/**
 * Hook to access toast functionality.
 * Returns { addToast, removeToast }.
 *
 * Usage:
 *   const { addToast } = useToast();
 *   addToast({ type: 'success', message: 'Feeds refreshed!' });
 */
export function useToast() {
  const ctx = useContext(ToastContext);
  if (!ctx) {
    // Fallback if used outside provider — no-op
    return {
      addToast: () => console.warn('[Toast] ToastProvider not found in component tree'),
      removeToast: () => {},
    };
  }
  return ctx;
}

export default ToastContext;