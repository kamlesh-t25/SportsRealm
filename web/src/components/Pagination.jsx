export default function Pagination({ page, totalPages, total, onPageChange }) {
  if (totalPages <= 1) return null;

  const prev = () => onPageChange(Math.max(0, page - 1));
  const next = () => onPageChange(Math.min(totalPages - 1, page + 1));

  return (
    <div className="pagination">
      <button type="button" className="btn btn-secondary btn-sm" disabled={page === 0} onClick={prev}>
        Previous
      </button>
      <span className="pagination-meta">
        Page {page + 1} of {totalPages}
        {total != null ? ` · ${total} total` : ''}
      </span>
      <button
        type="button"
        className="btn btn-secondary btn-sm"
        disabled={page >= totalPages - 1}
        onClick={next}
      >
        Next
      </button>
    </div>
  );
}

export function paginateItems(items, page, pageSize) {
  const total = items.length;
  const totalPages = Math.max(1, Math.ceil(total / pageSize));
  const safePage = Math.min(page, totalPages - 1);
  const start = safePage * pageSize;
  return {
    items: items.slice(start, start + pageSize),
    page: safePage,
    totalPages,
    total,
  };
}
