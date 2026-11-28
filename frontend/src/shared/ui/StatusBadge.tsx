import { humanize } from './format';

const TONES: Record<string, 'success' | 'info' | 'warning' | 'danger' | 'neutral'> = {
  ACTIVE: 'success',
  PUBLISHED: 'success',
  TRIAL: 'info',
  TRIALING: 'info',
  DRAFT: 'neutral',
  GRACE: 'warning',
  READ_ONLY: 'warning',
  RETIRED: 'neutral',
  SUSPENDED: 'danger',
  CLOSED: 'neutral',
};

/** Status shown as text plus colour (never colour alone). */
export function StatusBadge({ status }: { status: string }) {
  return <span className={`badge badge--${TONES[status] ?? 'neutral'}`}>{humanize(status)}</span>;
}
