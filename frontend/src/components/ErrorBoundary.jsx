import { Component } from 'react';
import { WarningCircle, ArrowCounterClockwise } from '../lib/icons';

/**
 * React Error Boundary that catches rendering errors and displays
 * a themed fallback UI with retry capability.
 *
 * Usage:
 *   <ErrorBoundary fallback={<CustomFallback />}>
 *     <MyComponent />
 *   </ErrorBoundary>
 */
class ErrorBoundary extends Component {
  constructor(props) {
    super(props);
    this.state = { hasError: false, error: null, errorInfo: null };
  }

  static getDerivedStateFromError(error) {
    return { hasError: true, error };
  }

  componentDidCatch(error, errorInfo) {
    this.setState({ errorInfo });
    // Log to console in development; could integrate with error tracking service
    if (import.meta.env.DEV) {
      console.error('[ErrorBoundary]', error, errorInfo);
    }
  }

  handleRetry = () => {
    this.setState({ hasError: false, error: null, errorInfo: null });
  };

  render() {
    if (!this.state.hasError) {
      return this.props.children;
    }

    if (this.props.fallback) {
      return typeof this.props.fallback === 'function'
        ? this.props.fallback(this.state.error, this.handleRetry)
        : this.props.fallback;
    }

    return (
      <div
        role="alert"
        style={{
          display: 'flex',
          flexDirection: 'column',
          alignItems: 'center',
          justifyContent: 'center',
          padding: 'var(--space-8)',
          textAlign: 'center',
          gap: 'var(--space-4)',
        }}
      >
        <WarningCircle
          size={40}
          weight="fill"
          style={{ color: 'var(--accent-red)' }}
          aria-hidden="true"
        />
        <h2
          style={{
            fontFamily: 'var(--font-mono)',
            fontSize: 'var(--text-lg)',
            fontWeight: 700,
            color: 'var(--accent-red)',
            margin: 0,
          }}
        >
          Component Error
        </h2>
        <p
          style={{
            color: 'var(--text-secondary)',
            fontSize: 'var(--text-sm)',
            maxWidth: '480px',
            margin: 0,
            lineHeight: 1.6,
          }}
        >
          {this.state.error?.message || 'An unexpected error occurred while rendering this component.'}
        </p>
        <button
          onClick={this.handleRetry}
          style={{
            display: 'inline-flex',
            alignItems: 'center',
            gap: 'var(--space-2)',
            padding: 'var(--space-2) var(--space-4)',
            borderRadius: 'var(--radius-md)',
            border: '1px solid var(--accent-cyan)',
            backgroundColor: 'transparent',
            color: 'var(--accent-cyan)',
            cursor: 'pointer',
            fontSize: 'var(--text-sm)',
            fontFamily: 'var(--font-mono)',
            transition: 'all var(--transition-fast)',
          }}
          onMouseEnter={(e) => {
            e.currentTarget.style.backgroundColor = 'var(--accent-cyan-a10)';
          }}
          onMouseLeave={(e) => {
            e.currentTarget.style.backgroundColor = 'transparent';
          }}
        >
          <ArrowCounterClockwise size={14} />
          Retry
        </button>
      </div>
    );
  }
}

export default ErrorBoundary;