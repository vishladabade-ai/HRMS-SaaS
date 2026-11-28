import type { ReactNode } from 'react';
import type { ApiError } from '@/shared/api/client';

/** Placeholder rows while a table loads for the first time. */
export function SkeletonRows({ rows = 5, columns }: { rows?: number; columns: number }) {
  return (
    <>
      {Array.from({ length: rows }, (_, r) => (
        <tr key={r} className="skeleton-row" aria-hidden="true">
          {Array.from({ length: columns }, (_, c) => (
            <td key={c}>
              <span className="skeleton" />
            </td>
          ))}
        </tr>
      ))}
    </>
  );
}

/** Block placeholder for detail pages. */
export function SkeletonBlock({ lines = 4 }: { lines?: number }) {
  return (
    <div className="skeleton-block" role="progressbar" aria-label="Loading">
      {Array.from({ length: lines }, (_, i) => (
        <span key={i} className="skeleton" />
      ))}
    </div>
  );
}

export function EmptyState({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="state state--empty">
      <p className="state__title">{title}</p>
      {children}
    </div>
  );
}

/** An API failure with a retry action; the trace id helps support find the request in logs. */
export function ErrorState({ error, onRetry }: { error: ApiError; onRetry?: () => void }) {
  const retryable = error.kind !== 'forbidden' && error.kind !== 'notFound';
  return (
    <div className="state state--error" role="alert">
      <p className="state__title">{error.message}</p>
      {error.traceId && <p className="muted small">Reference: {error.traceId}</p>}
      {onRetry && retryable && (
        <button type="button" className="button button--ghost" onClick={onRetry}>
          Try again
        </button>
      )}
    </div>
  );
}
