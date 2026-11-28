import type { FieldErrors } from '@/shared/ui/formErrors';
import type { RegisterTenantInput } from './api';

export interface RegisterTenantValues {
  name: string;
  code: string;
  legalName: string;
  country: string;
  planCode: string;
  adminName: string;
  adminEmail: string;
  companyDomain: string;
}

export const EMPTY_REGISTER_TENANT: RegisterTenantValues = {
  name: '',
  code: '',
  legalName: '',
  country: 'IN',
  planCode: '',
  adminName: '',
  adminEmail: '',
  companyDomain: '',
};

/** Server field paths → form fields. */
export const SERVER_FIELDS: Record<string, keyof RegisterTenantValues> = {
  'primaryAdmin.email': 'adminEmail',
  'primaryAdmin.name': 'adminName',
  primaryAdmin: 'adminEmail',
};

/** Error codes from TenantService that belong to one field. */
export const CODE_FIELDS: Record<string, keyof RegisterTenantValues> = {
  TENANT_CODE_TAKEN: 'code',
  TENANT_CODE_RESERVED: 'code',
  PLAN_NOT_AVAILABLE: 'planCode',
};

/** The same rules as RegisterTenantRequest, so most mistakes are caught before sending. */
export function validateRegisterTenant(v: RegisterTenantValues): FieldErrors {
  const e: FieldErrors = {};
  if (!v.name.trim()) e.name = 'Enter the organisation name.';
  else if (v.name.trim().length > 200) e.name = 'Use at most 200 characters.';
  if (!v.code) e.code = 'Enter a tenant code.';
  else if (!/^[a-z][a-z0-9-]{2,29}$/.test(v.code))
    e.code = "Use 3–30 lower-case letters, digits or '-', starting with a letter.";
  if (v.legalName.trim().length > 200) e.legalName = 'Use at most 200 characters.';
  if (!/^[A-Z]{2}$/.test(v.country)) e.country = 'Use a two-letter country code, e.g. IN.';
  if (!v.planCode) e.planCode = 'Choose a plan.';
  if (!v.adminName.trim()) e.adminName = "Enter the admin's name.";
  if (!v.adminEmail.trim()) e.adminEmail = "Enter the admin's work email.";
  else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v.adminEmail.trim()))
    e.adminEmail = 'Enter a valid email address.';
  if (v.companyDomain && !/^[a-z0-9.-]+\.[a-z]{2,}$/.test(v.companyDomain))
    e.companyDomain = 'Use a domain such as acme.in.';
  return e;
}

export function toRegisterTenantInput(v: RegisterTenantValues): RegisterTenantInput {
  return {
    code: v.code,
    name: v.name.trim(),
    legalName: v.legalName.trim() || undefined,
    country: v.country,
    planCode: v.planCode,
    primaryAdmin: { email: v.adminEmail.trim(), name: v.adminName.trim() },
    companyDomain: v.companyDomain || undefined,
  };
}

/** Suggests a code from the name (until the user edits the code themselves). */
export function suggestTenantCode(name: string): string {
  const slug = name
    .toLowerCase()
    .normalize('NFKD')
    .replace(/[̀-ͯ]/g, '') // drop accents: é → e, not "e-"
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .replace(/^[^a-z]+/, '');
  return slug.slice(0, 30).replace(/-+$/, '');
}
