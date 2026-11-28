import { TENANT_STATUSES, type TenantListQuery, type TenantSort, type TenantStatus } from './api';

/** Rows per page offered on the tenant list (the API allows up to 200). */
export const PAGE_SIZES = [10, 20, 50, 100];
const SORTABLE: TenantSort[] = ['name', 'code', 'createdAt', 'status'];

/**
 * List state lives in the URL (`?page=3&size=50&sort=name&dir=asc&status=ACTIVE&q=acme`), so
 * refresh, Back and shared links keep it. Pages are 1-based in the URL and 0-based in the API.
 * Anything invalid falls back to the default instead of breaking the page.
 */
export function readTenantQuery(params: URLSearchParams): TenantListQuery {
  const sort = params.get('sort') as TenantSort | null;
  const status = params.get('status') as TenantStatus | null;
  const size = Number(params.get('size'));
  const page = Math.floor(Number(params.get('page')));
  return {
    page: Number.isFinite(page) && page > 1 ? page - 1 : 0,
    size: PAGE_SIZES.includes(size) ? size : 20,
    q: params.get('q') ?? undefined,
    status: status && TENANT_STATUSES.includes(status) ? status : undefined,
    sort: sort && SORTABLE.includes(sort) ? sort : 'createdAt',
    direction: params.get('dir') === 'asc' ? 'asc' : 'desc',
  };
}
