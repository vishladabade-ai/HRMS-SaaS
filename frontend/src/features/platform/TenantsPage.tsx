import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useApiQuery } from '@/shared/api/useApiQuery';
import { useAuth } from '@/shared/auth/useAuth';
import { useDebouncedValue } from '@/shared/hooks/useDebouncedValue';
import { formatDate } from '@/shared/ui/format';
import { Pagination } from '@/shared/ui/Pagination';
import { EmptyState, ErrorState, SkeletonRows } from '@/shared/ui/states';
import { humanize } from '@/shared/ui/format';
import { StatusBadge } from '@/shared/ui/StatusBadge';
import {
  PERMS,
  platformApi,
  TENANT_STATUSES,
  type TenantListQuery,
  type TenantSort,
  type TenantStatus,
} from './api';

const SIZES = [10, 20, 50];
const COLUMNS: {
  key: TenantSort | 'country' | 'signupSource';
  label: string;
  sortable: boolean;
}[] = [
  { key: 'name', label: 'Name', sortable: true },
  { key: 'code', label: 'Code', sortable: true },
  { key: 'status', label: 'Status', sortable: true },
  { key: 'country', label: 'Country', sortable: false },
  { key: 'signupSource', label: 'Source', sortable: false },
  { key: 'createdAt', label: 'Created', sortable: true },
];

/** Reads list state from the URL so refresh, back and shared links keep page, filter and sort. */
function readQuery(params: URLSearchParams): TenantListQuery {
  const sort = params.get('sort') as TenantSort | null;
  const status = params.get('status') as TenantStatus | null;
  const size = Number(params.get('size'));
  return {
    page: Math.max(0, Number(params.get('page')) || 0),
    size: SIZES.includes(size) ? size : 20,
    q: params.get('q') ?? undefined,
    status: status && TENANT_STATUSES.includes(status) ? status : undefined,
    sort: sort && ['name', 'code', 'createdAt', 'status'].includes(sort) ? sort : 'createdAt',
    direction: params.get('dir') === 'asc' ? 'asc' : 'desc',
  };
}

export function TenantsPage() {
  const { hasPermission } = useAuth();
  const [params, setParams] = useSearchParams();
  const query = readQuery(params);
  const [search, setSearch] = useState(query.q ?? '');
  const debouncedSearch = useDebouncedValue(search.trim());

  const update = (changes: Record<string, string | number | undefined>, resetPage = true) => {
    const next = new URLSearchParams(params);
    for (const [k, v] of Object.entries(changes)) {
      if (v === undefined || v === '') next.delete(k);
      else next.set(k, String(v));
    }
    if (resetPage) next.delete('page');
    setParams(next, { replace: true });
  };

  // Apply the search once typing pauses (debounced, coding standards 12.5).
  useEffect(() => {
    if (debouncedSearch !== (query.q ?? '')) update({ q: debouncedSearch || undefined });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [debouncedSearch]);

  const key = JSON.stringify(query);
  const { data, meta, error, isLoading, isRefreshing, reload } = useApiQuery(key, (signal) =>
    platformApi.listTenants(query, signal),
  );

  const sortBy = (column: TenantSort) => {
    const direction = query.sort === column && query.direction === 'asc' ? 'desc' : 'asc';
    update({ sort: column, dir: direction });
  };
  const filtered = Boolean(query.q || query.status);

  return (
    <>
      <div className="page-header">
        <h1 className="page-title">Tenants</h1>
        {hasPermission(PERMS.tenantCreate) && (
          <Link className="button button--primary" to="/platform/tenants/new">
            Register tenant
          </Link>
        )}
      </div>

      <div className="toolbar" role="search">
        <label className="toolbar__search">
          <span className="visually-hidden">Search tenants</span>
          <input
            type="search"
            placeholder="Search by name or code"
            value={search}
            maxLength={100}
            onChange={(e) => setSearch(e.target.value)}
          />
        </label>
        <label>
          <span className="visually-hidden">Status</span>
          <select
            value={query.status ?? ''}
            onChange={(e) => update({ status: e.target.value || undefined })}
          >
            <option value="">All statuses</option>
            {TENANT_STATUSES.map((s) => (
              <option key={s} value={s}>
                {humanize(s)}
              </option>
            ))}
          </select>
        </label>
        {filtered && (
          <button
            type="button"
            className="button button--ghost"
            onClick={() => {
              setSearch('');
              update({ q: undefined, status: undefined });
            }}
          >
            Clear filters
          </button>
        )}
      </div>

      {error && !data ? (
        <ErrorState error={error} onRetry={reload} />
      ) : (
        <div className="table-card" aria-busy={isLoading || isRefreshing}>
          {error && <ErrorState error={error} onRetry={reload} />}
          <div className="table-scroll">
            <table className={`table${isRefreshing ? ' table--refreshing' : ''}`}>
              <thead>
                <tr>
                  {COLUMNS.map((c) => {
                    const active = c.sortable && query.sort === c.key;
                    return (
                      <th
                        key={c.key}
                        scope="col"
                        aria-sort={
                          active
                            ? query.direction === 'asc'
                              ? 'ascending'
                              : 'descending'
                            : undefined
                        }
                      >
                        {c.sortable ? (
                          <button
                            type="button"
                            className="table__sort"
                            onClick={() => sortBy(c.key as TenantSort)}
                          >
                            {c.label}
                            <span aria-hidden="true">
                              {active ? (query.direction === 'asc' ? ' ▲' : ' ▼') : ''}
                            </span>
                          </button>
                        ) : (
                          c.label
                        )}
                      </th>
                    );
                  })}
                </tr>
              </thead>
              <tbody>
                {isLoading && <SkeletonRows columns={COLUMNS.length} />}
                {data?.map((t) => (
                  <tr key={t.id}>
                    <td data-label="Name">
                      <Link to={`/platform/tenants/${t.id}`}>{t.name}</Link>
                    </td>
                    <td data-label="Code">
                      <code>{t.code}</code>
                    </td>
                    <td data-label="Status">
                      <StatusBadge status={t.status} />
                    </td>
                    <td data-label="Country">{t.country}</td>
                    <td data-label="Source">{humanize(t.signupSource)}</td>
                    <td data-label="Created">{formatDate(t.createdAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {data && data.length === 0 && (
            <EmptyState title={filtered ? 'No tenants match these filters.' : 'No tenants yet.'}>
              {!filtered && hasPermission(PERMS.tenantCreate) && (
                <Link className="button button--primary" to="/platform/tenants/new">
                  Register the first tenant
                </Link>
              )}
            </EmptyState>
          )}
          {meta && meta.totalElements > 0 && (
            <Pagination
              meta={meta}
              busy={isRefreshing}
              sizes={SIZES}
              onPageChange={(page) => update({ page: page || undefined }, false)}
              onSizeChange={(size) => update({ size })}
            />
          )}
        </div>
      )}
    </>
  );
}
