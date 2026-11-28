import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useApiQuery } from '@/shared/api/useApiQuery';
import { useAuth } from '@/shared/auth/useAuth';
import { formatDate, formatDateTime, formatLimit, formatMoney } from '@/shared/ui/format';
import { EmptyState, ErrorState, SkeletonBlock } from '@/shared/ui/states';
import { humanize } from '@/shared/ui/format';
import { StatusBadge } from '@/shared/ui/StatusBadge';
import { PERMS, platformApi } from './api';
import { ResendInvitationButton } from './ResendInvitationButton';
import { EditTenantDialog, StatusChangeDialog } from './TenantActions';

type OpenDialog = 'edit' | 'suspend' | 'reactivate' | null;

const SUSPENDABLE = new Set(['TRIAL', 'ACTIVE', 'GRACE', 'READ_ONLY']);

export function TenantDetailPage() {
  const { id = '' } = useParams();
  const { hasPermission } = useAuth();
  const [dialog, setDialog] = useState<OpenDialog>(null);
  const [revision, setRevision] = useState(0);

  // Detail, entitlements and history load in parallel; each part shows its own state.
  const tenant = useApiQuery(`tenant:${id}:${revision}`, (s) => platformApi.getTenant(id, s));
  const entitlements = useApiQuery(`ent:${id}:${revision}`, (s) => platformApi.entitlements(id, s));
  const history = useApiQuery(`hist:${id}:${revision}`, (s) => platformApi.statusHistory(id, s));

  const afterChange = () => {
    setDialog(null);
    setRevision((r) => r + 1);
  };
  const closeDialog = () => {
    setDialog(null);
    if (dialog === 'edit') tenant.reload(); // a 409 means newer data exists
  };

  const t = tenant.data;
  return (
    <>
      <nav className="breadcrumbs" aria-label="Breadcrumb">
        <Link to="/platform/tenants">Tenants</Link> <span aria-hidden="true">/</span>{' '}
        {t?.name ?? 'Tenant'}
      </nav>

      {tenant.error && !t && <ErrorState error={tenant.error} onRetry={tenant.reload} />}
      {tenant.isLoading && <SkeletonBlock lines={6} />}

      {t && (
        <>
          <div className="page-header">
            <div>
              <h1 className="page-title">
                {t.name} <StatusBadge status={t.status} />
              </h1>
              <p className="muted">
                <code>{t.code}</code> · registered {formatDate(t.createdAt)}
              </p>
            </div>
            <div className="page-header__actions">
              {hasPermission(PERMS.tenantUpdate) && t.status !== 'CLOSED' && (
                <button
                  type="button"
                  className="button button--ghost"
                  onClick={() => setDialog('edit')}
                >
                  Edit details
                </button>
              )}
              {hasPermission(PERMS.tenantSuspend) && SUSPENDABLE.has(t.status) && (
                <button
                  type="button"
                  className="button button--danger"
                  onClick={() => setDialog('suspend')}
                >
                  Suspend
                </button>
              )}
              {hasPermission(PERMS.tenantSuspend) && t.status === 'SUSPENDED' && (
                <button
                  type="button"
                  className="button button--primary"
                  onClick={() => setDialog('reactivate')}
                >
                  Reactivate
                </button>
              )}
            </div>
          </div>

          <div className="grid">
            <section className="card" aria-labelledby="org-heading">
              <h2 id="org-heading">Organisation</h2>
              <dl className="details">
                <dt>Legal name</dt>
                <dd>{t.legalName ?? '—'}</dd>
                <dt>Country</dt>
                <dd>{t.country}</dd>
                <dt>Data region</dt>
                <dd>{t.region}</dd>
                <dt>Company domain</dt>
                <dd>{t.companyDomain ?? '—'}</dd>
                <dt>Signed up via</dt>
                <dd>{humanize(t.signupSource)}</dd>
                <dt>Primary admin</dt>
                <dd>
                  {t.primaryAdmin.name}
                  <br />
                  <span className="muted">{t.primaryAdmin.email}</span>
                  {hasPermission(PERMS.tenantUpdate) && t.status !== 'CLOSED' && (
                    <div>
                      <ResendInvitationButton
                        email={t.primaryAdmin.email}
                        name={t.primaryAdmin.name}
                      />
                    </div>
                  )}
                </dd>
              </dl>
            </section>

            <section className="card" aria-labelledby="sub-heading">
              <h2 id="sub-heading">Subscription</h2>
              {t.subscription ? (
                <dl className="details">
                  <dt>Plan</dt>
                  <dd>
                    {t.subscription.planCode} v{t.subscription.planVersion}
                  </dd>
                  <dt>Status</dt>
                  <dd>
                    <StatusBadge status={t.subscription.status} />
                  </dd>
                  <dt>Current period</dt>
                  <dd>
                    {formatDate(t.subscription.periodStart)} –{' '}
                    {formatDate(t.subscription.periodEnd)}
                  </dd>
                  <dt>Price</dt>
                  <dd>{formatMoney(t.subscription.price)}</dd>
                </dl>
              ) : (
                <EmptyState title="No current subscription." />
              )}
            </section>

            <section className="card" aria-labelledby="ent-heading">
              <h2 id="ent-heading">What they can use now</h2>
              {entitlements.isLoading && <SkeletonBlock lines={3} />}
              {entitlements.error && (
                <ErrorState error={entitlements.error} onRetry={entitlements.reload} />
              )}
              {entitlements.data && (
                <>
                  <dl className="details">
                    <dt>Sign-in</dt>
                    <dd>{entitlements.data.loginAllowed ? 'Allowed' : 'Blocked'}</dd>
                    <dt>Changes</dt>
                    <dd>{entitlements.data.writesAllowed ? 'Allowed' : 'Read-only'}</dd>
                    <dt>Employees</dt>
                    <dd>{formatLimit(entitlements.data.limits?.maxEmployees)}</dd>
                    <dt>Users</dt>
                    <dd>{formatLimit(entitlements.data.limits?.maxUsers)}</dd>
                    <dt>Storage</dt>
                    <dd>{formatLimit(entitlements.data.limits?.maxStorageGb, ' GB')}</dd>
                  </dl>
                  <h3 className="subheading">Modules ({entitlements.data.modules.length})</h3>
                  <ul className="chips">
                    {[...entitlements.data.modules].sort().map((m) => (
                      <li key={m} className="chip">
                        {humanize(m)}
                      </li>
                    ))}
                  </ul>
                </>
              )}
            </section>

            <section className="card" aria-labelledby="hist-heading">
              <h2 id="hist-heading">Status history</h2>
              {history.isLoading && <SkeletonBlock lines={3} />}
              {history.error && <ErrorState error={history.error} onRetry={history.reload} />}
              {history.data?.length === 0 && <EmptyState title="No status changes yet." />}
              {history.data && history.data.length > 0 && (
                <ol className="timeline">
                  {history.data.map((h) => (
                    <li key={`${h.changedAt}-${h.toStatus}`}>
                      <div>
                        {h.fromStatus ? (
                          <>
                            <StatusBadge status={h.fromStatus} /> →{' '}
                            <StatusBadge status={h.toStatus} />
                          </>
                        ) : (
                          <StatusBadge status={h.toStatus} />
                        )}
                      </div>
                      <div>{h.reason}</div>
                      <div className="muted small">{formatDateTime(h.changedAt)}</div>
                    </li>
                  ))}
                </ol>
              )}
            </section>
          </div>

          {dialog === 'edit' && (
            <EditTenantDialog tenant={t} onDone={afterChange} onClose={closeDialog} />
          )}
          {(dialog === 'suspend' || dialog === 'reactivate') && (
            <StatusChangeDialog
              tenant={t}
              action={dialog}
              onDone={afterChange}
              onClose={closeDialog}
            />
          )}
        </>
      )}
    </>
  );
}
