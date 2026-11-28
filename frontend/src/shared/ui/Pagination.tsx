import type { PageMeta } from '@/shared/api/client';

interface Props {
  meta: PageMeta;
  onPageChange: (page: number) => void;
  onSizeChange?: (size: number) => void;
  sizes?: number[];
  busy?: boolean;
}

/** Server-side pagination controls (pages are 0-based in the API, 1-based on screen). */
export function Pagination({
  meta,
  onPageChange,
  onSizeChange,
  sizes = [10, 20, 50],
  busy,
}: Props) {
  const { page, size, totalElements, totalPages } = meta;
  const from = totalElements === 0 ? 0 : page * size + 1;
  const to = Math.min(totalElements, (page + 1) * size);

  return (
    <nav className="pagination" aria-label="Pagination">
      <span className="muted">
        {from}–{to} of {totalElements}
      </span>
      {onSizeChange && (
        <label className="pagination__size">
          Rows
          <select
            value={size}
            onChange={(e) => onSizeChange(Number(e.target.value))}
            disabled={busy}
          >
            {sizes.map((s) => (
              <option key={s} value={s}>
                {s}
              </option>
            ))}
          </select>
        </label>
      )}
      <button
        type="button"
        className="button button--ghost"
        onClick={() => onPageChange(page - 1)}
        disabled={busy || page <= 0}
      >
        Previous
      </button>
      <span aria-live="polite">
        Page {totalPages === 0 ? 0 : page + 1} of {totalPages}
      </span>
      <button
        type="button"
        className="button button--ghost"
        onClick={() => onPageChange(page + 1)}
        disabled={busy || page + 1 >= totalPages}
      >
        Next
      </button>
    </nav>
  );
}
