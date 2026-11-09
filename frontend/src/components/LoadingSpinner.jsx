/**
 * Accessible loading spinner with optional text label.
 * Uses role="status" and aria-live for screen reader announcements.
 *
 * @param {string} text - Loading text to display (default: 'LOADING')
 * @param {string} size - Spinner size: 'sm', 'md', 'lg' (default: 'md')
 */
function LoadingSpinner({ text = 'LOADING', size = 'md' }) {
  const sizeMap = {
    sm: 24,
    md: 48,
    lg: 64,
  };
  const ringSize = sizeMap[size] || sizeMap.md;
  const borderSize = size === 'sm' ? 2 : 3;

  return (
    <div
      className="loading-spinner"
      role="status"
      aria-live="polite"
      aria-label={text}
    >
      <div
        className="loading-spinner__ring"
        style={{
          width: `${ringSize}px`,
          height: `${ringSize}px`,
          borderWidth: `${borderSize}px`,
        }}
      />
      <div className="loading-spinner__text blink-cursor">{text}</div>
      {/* Screen reader only: announces loading state */}
      <span className="sr-only">Loading: {text}</span>
    </div>
  );
}

export default LoadingSpinner;