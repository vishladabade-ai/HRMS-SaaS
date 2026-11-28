/** platform-service tenants and plans (FRD 01). Types mirror the API responses exactly. */
import { api } from '@/shared/api/client';

export interface Money {
  /** Decimal string, e.g. "60.00". */
  amount: string;
  currency: string;
}

export interface Limits {
  maxEmployees: number | null;
  maxUsers: number | null;
  maxStorageGb: number | null;
}

export type TenantStatus = 'TRIAL' | 'ACTIVE' | 'GRACE' | 'READ_ONLY' | 'SUSPENDED' | 'CLOSED';
export const TENANT_STATUSES: TenantStatus[] = [
  'TRIAL',
  'ACTIVE',
  'GRACE',
  'READ_ONLY',
  'SUSPENDED',
  'CLOSED',
];

export interface TenantSummary {
  id: string;
  code: string;
  name: string;
  country: string;
  status: TenantStatus;
  signupSource: string;
  createdAt: string;
}

export interface Subscription {
  id: string;
  planCode: string;
  planVersion: number;
  status: string;
  periodStart: string;
  periodEnd: string;
  price: Money;
}

export interface Tenant {
  id: string;
  code: string;
  name: string;
  legalName: string | null;
  country: string;
  region: string;
  status: TenantStatus;
  primaryAdmin: { email: string; name: string };
  companyDomain: string | null;
  signupSource: string;
  subscription: Subscription | null;
  createdAt: string;
  /** Optimistic-lock version; send it back when editing. */
  version: number;
}

export interface Entitlements {
  tenantId: string;
  tenantStatus: TenantStatus;
  loginAllowed: boolean;
  writesAllowed: boolean;
  planCode: string | null;
  planVersion: number | null;
  modules: string[];
  limits: Limits | null;
}

export interface StatusChange {
  fromStatus: TenantStatus | null;
  toStatus: TenantStatus;
  reason: string;
  changedAt: string;
  changedBy: string | null;
}

export interface Plan {
  id: string;
  code: string;
  version: number;
  name: string;
  description: string | null;
  pricingModel: 'PER_EMPLOYEE' | 'FLAT';
  price: Money;
  billingPeriod: 'MONTHLY' | 'ANNUAL';
  trialDays: number | null;
  limits: Limits;
  status: 'DRAFT' | 'PUBLISHED' | 'RETIRED';
  modules: string[];
  entitledModules: string[];
}

export type TenantSort = 'name' | 'code' | 'createdAt' | 'status';

export interface TenantListQuery {
  page: number;
  size: number;
  q?: string;
  status?: TenantStatus;
  sort: TenantSort;
  direction: 'asc' | 'desc';
}

export interface RegisterTenantInput {
  code: string;
  name: string;
  legalName?: string;
  country: string;
  planCode: string;
  primaryAdmin: { email: string; name: string };
  companyDomain?: string;
}

const BASE = '/api/v1/platform';

export const platformApi = {
  listTenants: (q: TenantListQuery, signal?: AbortSignal) =>
    api.get<TenantSummary[]>(`${BASE}/tenants`, {
      signal,
      query: {
        page: q.page,
        size: q.size,
        q: q.q,
        sort: `${q.sort},${q.direction}`,
        filter: q.status ? `status:eq:${q.status}` : undefined,
      },
    }),
  getTenant: (id: string, signal?: AbortSignal) =>
    api.get<Tenant>(`${BASE}/tenants/${encodeURIComponent(id)}`, { signal }),
  entitlements: (id: string, signal?: AbortSignal) =>
    api.get<Entitlements>(`${BASE}/tenants/${encodeURIComponent(id)}/entitlements`, { signal }),
  statusHistory: (id: string, signal?: AbortSignal) =>
    api.get<StatusChange[]>(`${BASE}/tenants/${encodeURIComponent(id)}/status-history`, { signal }),
  registerTenant: (input: RegisterTenantInput) => api.post<Tenant>(`${BASE}/tenants`, input),
  updateTenant: (id: string, body: { version: number; name: string; legalName: string | null }) =>
    api.patch<Tenant>(`${BASE}/tenants/${encodeURIComponent(id)}`, body),
  suspend: (id: string, reason: string) =>
    api.post<Tenant>(`${BASE}/tenants/${encodeURIComponent(id)}/actions/suspend`, { reason }),
  reactivate: (id: string, reason: string) =>
    api.post<Tenant>(`${BASE}/tenants/${encodeURIComponent(id)}/actions/reactivate`, { reason }),
  listPlans: (signal?: AbortSignal) => api.get<Plan[]>(`${BASE}/plans`, { signal }),
  publishPlan: (id: string) =>
    api.post<Plan>(`${BASE}/plans/${encodeURIComponent(id)}/actions/publish`),
  /** identity-service: new one-time link for a user who has not set a password yet. */
  resendInvitation: (email: string) =>
    api.post<InvitationSent>('/api/v1/identity/invitations', { email }),
};

export interface InvitationSent {
  userId: string;
  email: string;
  expiresAt: string;
}

export const PERMS = {
  tenantView: 'platform.tenant.view',
  tenantCreate: 'platform.tenant.create',
  tenantUpdate: 'platform.tenant.update',
  tenantSuspend: 'platform.tenant.suspend',
  planConfigure: 'platform.plan.configure',
} as const;

/** Plans from the smallest tier to the largest (fewest modules first), then by code. */
export function byTier(a: Plan, b: Plan): number {
  return (
    a.entitledModules.length - b.entitledModules.length ||
    a.code.localeCompare(b.code) ||
    a.version - b.version
  );
}
