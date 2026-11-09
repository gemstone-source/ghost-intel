/**
 * Metric card component for dashboard statistics.
 * Accessible with semantic HTML and ARIA attributes.
 *
 * @param {string} label - Metric label (e.g., "Total Articles")
 * @param {string|number} value - Metric value
 * @param {ReactNode} icon - Optional icon element
 * @param {string|number} trend - Trend value (e.g., "+12%")
 * @param {'up'|'down'|'neutral'} trendDirection - Trend direction
 */
function MetricCard({ label, value, icon, trend, trendDirection }) {
  const trendArrow = trendDirection === 'up' ? '↑' : trendDirection === 'down' ? '↓' : '→';
  const trendLabel = trendDirection === 'up' ? 'increasing' : trendDirection === 'down' ? 'decreasing' : 'stable';

  return (
    <div
      className="metric-card hover-lift"
      role="article"
      aria-label={`${label}: ${value}${trend ? `, ${trendLabel} by ${trend}` : ''}`}
    >
      {icon && (
        <div className="metric-card__icon" aria-hidden="true">
          {icon}
        </div>
      )}
      <div className="metric-card__label">{label}</div>
      <div className="metric-card__value" aria-hidden="true">{value}</div>
      {trend !== undefined && trend !== null && (
        <div
          className={`metric-card__trend ${trendDirection || ''}`}
          aria-label={`Trend: ${trendLabel}, ${trend}`}
        >
          {trendArrow} {trend}
        </div>
      )}
    </div>
  );
}

export default MetricCard;