import { Shield, Newspaper, MagnifyingGlass } from '../lib/icons';

const ICON_MAP = {
  shield: Shield,
  newspaper: Newspaper,
  search: MagnifyingGlass,
};

/**
 * Reusable empty state component with icon, title, description, and optional action.
 *
 * @param {string} icon - Icon key ('shield', 'newspaper', 'search') or React node
 * @param {string} title - Primary message
 * @param {string} description - Secondary explanatory text
 * @param {ReactNode} action - Optional action button/node
 */
function EmptyState({ icon = 'shield', title, description, action }) {
  const IconNode = typeof icon === 'string' ? ICON_MAP[icon] : null;

  return (
    <div
      className="empty-state"
      role="status"
      aria-label={title || 'Empty state'}
    >
      <div className="empty-state__icon" aria-hidden="true">
        {IconNode ? <IconNode size={48} weight="thin" style={{ color: 'var(--text-muted)' }} /> : icon}
      </div>
      {title && (
        <h3
          style={{
            fontFamily: 'var(--font-mono)',
            fontSize: 'var(--text-base)',
            fontWeight: 600,
            color: 'var(--text-secondary)',
            margin: 0,
          }}
        >
          {title}
        </h3>
      )}
      {description && (
        <p className="empty-state__text">{description}</p>
      )}
      {action && (
        <div style={{ marginTop: 'var(--space-2)' }}>
          {action}
        </div>
      )}
    </div>
  );
}

export default EmptyState;