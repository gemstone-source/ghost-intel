/**
 * Accessible pagination component with ARIA labels and keyboard support.
 *
 * @param {number} page - Current page number
 * @param {number} size - Items per page
 * @param {number} totalCount - Total number of items
 * @param {function} onPageChange - Callback when page changes
 */
function Pagination({ page, size, totalCount, onPageChange }) {
  const totalPages = Math.max(1, Math.ceil(totalCount / size));
  const currentPage = Math.min(page, totalPages);

  const getPageNumbers = () => {
    const pages = [];
    const maxVisible = 5;
    let start = Math.max(1, currentPage - Math.floor(maxVisible / 2));
    let end = Math.min(totalPages, start + maxVisible - 1);

    if (end - start + 1 < maxVisible) {
      start = Math.max(1, end - maxVisible + 1);
    }

    if (start > 1) {
      pages.push(1);
      if (start > 2) pages.push('...');
    }

    for (let i = start; i <= end; i++) {
      pages.push(i);
    }

    if (end < totalPages) {
      if (end < totalPages - 1) pages.push('...');
      pages.push(totalPages);
    }

    return pages;
  };

  if (totalCount === 0) return null;

  const startItem = (currentPage - 1) * size + 1;
  const endItem = Math.min(currentPage * size, totalCount);

  return (
    <nav
      className="pagination"
      role="navigation"
      aria-label="Pagination"
    >
      <button
        className="pagination__btn"
        disabled={currentPage <= 1}
        onClick={() => onPageChange(currentPage - 1)}
        aria-label="Go to previous page"
      >
        ‹
      </button>

      {getPageNumbers().map((p, idx) =>
        p === '...' ? (
          <span
            key={`ellipsis-${idx}`}
            style={{ color: 'var(--text-muted)', padding: '0 var(--space-1)' }}
            aria-hidden="true"
          >
            …
          </span>
        ) : (
          <button
            key={p}
            className={`pagination__btn ${p === currentPage ? 'active' : ''}`}
            onClick={() => onPageChange(p)}
            aria-label={`Go to page ${p}`}
            aria-current={p === currentPage ? 'page' : undefined}
          >
            {p}
          </button>
        )
      )}

      <button
        className="pagination__btn"
        disabled={currentPage >= totalPages}
        onClick={() => onPageChange(currentPage + 1)}
        aria-label="Go to next page"
      >
        ›
      </button>

      <span className="pagination__info" aria-live="polite">
        {startItem.toLocaleString()}–{endItem.toLocaleString()} of {totalCount.toLocaleString()}
      </span>
    </nav>
  );
}

export default Pagination;