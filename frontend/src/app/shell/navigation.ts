import type { HrmsUser } from '@/shared/auth/session';

/**
 * The app's menu. Each module adds its entries here; an entry is shown only when the user has at
 * least one of `anyPermission` and, if set, the right `userType`. Hiding a link is a convenience,
 * not security: the backend checks every request.
 */
export interface NavItem {
  to: string;
  label: string;
  section: 'Main' | 'Platform' | 'Settings';
  anyPermission?: string[];
  userType?: HrmsUser['userType'];
}

export const NAV_ITEMS: NavItem[] = [
  { to: '/', label: 'Home', section: 'Main' },
  {
    to: '/platform/tenants',
    label: 'Tenants',
    section: 'Platform',
    userType: 'PLATFORM',
    anyPermission: ['platform.tenant.view'],
  },
  {
    to: '/platform/plans',
    label: 'Plans',
    section: 'Platform',
    userType: 'PLATFORM',
    anyPermission: ['platform.plan.configure', 'platform.tenant.create', 'platform.tenant.view'],
  },
  { to: '/system-status', label: 'System status', section: 'Platform', userType: 'PLATFORM' },
];

export function visibleNavItems(user: HrmsUser, items: NavItem[] = NAV_ITEMS): NavItem[] {
  return items.filter(
    (item) =>
      (!item.userType || item.userType === user.userType) &&
      (!item.anyPermission?.length || item.anyPermission.some((p) => user.permissions.includes(p))),
  );
}
