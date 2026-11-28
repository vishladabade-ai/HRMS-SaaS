import type { Entitlements, Plan, StatusChange, Tenant, TenantSummary } from './api';

export const TENANT_ID = '01a220a4-faad-7da2-a1c9-6974828f8990';

export const tenantSummary = (over: Partial<TenantSummary> = {}): TenantSummary => ({
  id: TENANT_ID,
  code: 'initech',
  name: 'Initech Ltd',
  country: 'IN',
  status: 'ACTIVE',
  signupSource: 'ADMIN',
  createdAt: '2026-11-28T05:33:32Z',
  ...over,
});

export const tenant = (over: Partial<Tenant> = {}): Tenant => ({
  id: TENANT_ID,
  code: 'initech',
  name: 'Initech Ltd',
  legalName: null,
  country: 'IN',
  region: 'ap-south-1',
  status: 'ACTIVE',
  primaryAdmin: { email: 'bill@initech.in', name: 'Bill Lumbergh' },
  companyDomain: null,
  signupSource: 'ADMIN',
  subscription: {
    id: 's1',
    planCode: 'STARTER',
    planVersion: 1,
    status: 'ACTIVE',
    periodStart: '2026-11-28',
    periodEnd: '2026-12-28',
    price: { amount: '60.00', currency: 'INR' },
  },
  createdAt: '2026-11-28T05:33:32Z',
  version: 1,
  ...over,
});

export const entitlements = (over: Partial<Entitlements> = {}): Entitlements => ({
  tenantId: TENANT_ID,
  tenantStatus: 'ACTIVE',
  loginAllowed: true,
  writesAllowed: true,
  planCode: 'STARTER',
  planVersion: 1,
  modules: ['CORE_HR', 'LEAVE'],
  limits: { maxEmployees: 200, maxUsers: 250, maxStorageGb: 20 },
  ...over,
});

export const history: StatusChange[] = [
  {
    fromStatus: null,
    toStatus: 'ACTIVE',
    reason: 'Tenant registered on plan STARTER',
    changedAt: '2026-11-28T05:33:32Z',
    changedBy: null,
  },
];

export const plan = (over: Partial<Plan> = {}): Plan => ({
  id: 'p-starter',
  code: 'STARTER',
  version: 1,
  name: 'Starter',
  description: 'Core HR, leave and attendance',
  pricingModel: 'PER_EMPLOYEE',
  price: { amount: '60.00', currency: 'INR' },
  billingPeriod: 'MONTHLY',
  trialDays: null,
  limits: { maxEmployees: 200, maxUsers: 250, maxStorageGb: 20 },
  status: 'PUBLISHED',
  modules: ['CORE_HR', 'LEAVE'],
  entitledModules: ['ACCESS', 'CORE_HR', 'LEAVE'],
  ...over,
});
