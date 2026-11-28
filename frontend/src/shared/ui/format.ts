/** Display formatting in the user's locale. Values from the API stay ISO strings. */

export function formatDate(iso: string | null | undefined): string {
  if (!iso) return '—';
  const date = new Date(iso.length === 10 ? `${iso}T00:00:00` : iso);
  return Number.isNaN(date.getTime())
    ? iso
    : date.toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' });
}

export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return '—';
  const date = new Date(iso);
  return Number.isNaN(date.getTime())
    ? iso
    : date.toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' });
}

/** Money comes as a decimal string (never a float) plus an ISO currency. */
export function formatMoney(
  money: { amount: string; currency: string } | null | undefined,
): string {
  if (!money) return '—';
  const amount = Number(money.amount);
  if (Number.isNaN(amount)) return `${money.amount} ${money.currency}`;
  try {
    return new Intl.NumberFormat(undefined, { style: 'currency', currency: money.currency }).format(
      amount,
    );
  } catch {
    return `${money.amount} ${money.currency}`;
  }
}

export function formatLimit(value: number | null | undefined, unit = ''): string {
  return value === null || value === undefined ? 'Unlimited' : `${value.toLocaleString()}${unit}`;
}

/** "READ_ONLY" → "Read only". */
export function humanize(value: string): string {
  const text = value.replace(/_/g, ' ').toLowerCase();
  return text.charAt(0).toUpperCase() + text.slice(1);
}

const MODULE_LABELS: Record<string, string> = {
  ACCESS: 'Access control',
  CORE_HR: 'Core HR',
  ESS: 'Employee self-service',
  MSS: 'Manager self-service',
  ORGANIZATION: 'Organisation',
  SECURITY_AUDIT: 'Security & audit',
  SYSTEM_CONFIG: 'System configuration',
};

/** Display name of a module code ("CORE_HR" -> "Core HR"). */
export function moduleLabel(code: string): string {
  return MODULE_LABELS[code] ?? humanize(code);
}
