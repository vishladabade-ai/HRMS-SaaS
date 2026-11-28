import { useState } from 'react';
import { ApiError } from '@/shared/api/client';
import { useApiQuery } from '@/shared/api/useApiQuery';
import { useAuth } from '@/shared/auth/useAuth';
import { formatLimit, formatMoney } from '@/shared/ui/format';
import { EmptyState, ErrorState, SkeletonBlock } from '@/shared/ui/states';
import { humanize } from '@/shared/ui/format';
import { StatusBadge } from '@/shared/ui/StatusBadge';
import { useToast } from '@/shared/ui/toast';
import { PERMS, platformApi, type Plan } from './api';

function priceText(p: Plan): string {
  const per = p.pricingModel === 'PER_EMPLOYEE' ? ' per employee' : '';
  return `${formatMoney(p.price)}${per} / ${p.billingPeriod === 'ANNUAL' ? 'year' : 'month'}`;
}

/** Sellable plans with their limits and modules (read-only here; plan editing comes later). */
export function PlansPage() {
  const { hasPermission } = useAuth();
  const toast = useToast();
  const plans = useApiQuery('plans', (signal) => platformApi.listPlans(signal));
  const [publishing, setPublishing] = useState<string | null>(null);
  const [showRetired, setShowRetired] = useState(false);

  const publish = async (plan: Plan) => {
    if (publishing) return;
    if (
      !window.confirm(
        `Publish ${plan.name} v${plan.version}? The previous published version is retired.`,
      )
    )
      return;
    setPublishing(plan.id);
    try {
      await platformApi.publishPlan(plan.id);
      toast.success(`${plan.name} v${plan.version} is published.`);
      plans.reload();
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not publish the plan.');
    } finally {
      setPublishing(null);
    }
  };

  const visible = plans.data?.filter((p) => showRetired || p.status !== 'RETIRED') ?? [];
  const retiredCount = plans.data?.filter((p) => p.status === 'RETIRED').length ?? 0;

  return (
    <>
      <div className="page-header">
        <h1 className="page-title">Plans</h1>
        {retiredCount > 0 && (
          <label className="checkbox">
            <input
              type="checkbox"
              checked={showRetired}
              onChange={(e) => setShowRetired(e.target.checked)}
            />
            Show retired versions ({retiredCount})
          </label>
        )}
      </div>

      {plans.isLoading && <SkeletonBlock lines={6} />}
      {plans.error && <ErrorState error={plans.error} onRetry={plans.reload} />}
      {plans.data && visible.length === 0 && <EmptyState title="No plans yet." />}

      <div className="plan-grid">
        {visible.map((p) => (
          <article key={p.id} className="card plan" aria-labelledby={`plan-${p.id}`}>
            <header className="plan__header">
              <h2 id={`plan-${p.id}`}>
                {p.name} <span className="muted small">v{p.version}</span>
              </h2>
              <StatusBadge status={p.status} />
            </header>
            <p className="plan__price">{priceText(p)}</p>
            {p.description && <p className="muted">{p.description}</p>}
            <dl className="details">
              <dt>Code</dt>
              <dd>
                <code>{p.code}</code>
              </dd>
              <dt>Trial</dt>
              <dd>{p.trialDays ? `${p.trialDays} days` : 'None'}</dd>
              <dt>Employees</dt>
              <dd>{formatLimit(p.limits.maxEmployees)}</dd>
              <dt>Users</dt>
              <dd>{formatLimit(p.limits.maxUsers)}</dd>
              <dt>Storage</dt>
              <dd>{formatLimit(p.limits.maxStorageGb, ' GB')}</dd>
            </dl>
            <details className="plan__modules">
              <summary>
                {p.entitledModules.length} modules ({p.modules.length} chosen, the rest included)
              </summary>
              <ul className="chips">
                {[...p.entitledModules].sort().map((m) => (
                  <li key={m} className={`chip${p.modules.includes(m) ? '' : ' chip--muted'}`}>
                    {humanize(m)}
                  </li>
                ))}
              </ul>
            </details>
            {p.status === 'DRAFT' && hasPermission(PERMS.planConfigure) && (
              <button
                type="button"
                className="button button--primary"
                onClick={() => void publish(p)}
                disabled={publishing !== null}
              >
                {publishing === p.id ? 'Publishing…' : 'Publish'}
              </button>
            )}
          </article>
        ))}
      </div>
    </>
  );
}
