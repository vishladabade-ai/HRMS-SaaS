import type { HrmsUser } from '@/shared/auth/session';

/** Icon names the shell knows how to draw (keeps this file free of JSX). */
export type NavIcon = 'home' | 'tenants' | 'plans' | 'status';

/**
 * The app's menu. Each module adds its entries here; an entry is shown only when the user has at
 * least one of `anyPermission` and, if set, the right `userType`. Hiding a link is a convenience,
 * not security: the backend checks every request.
 */
export interface NavItem {
  to: string;
  label: string;
  icon: NavIcon;
  section: 'Main' | 'Platform' | 'Settings';
  anyPermission?: string[];
  userType?: HrmsUser['userType'];
}

export const NAV_ITEMS: NavItem[] = [
  { to: '/', label: 'Home', icon: 'home', section: 'Main' },
  {
    to: '/platform/tenants',
    label: 'Tenants',
    icon: 'tenants',
    section: 'Platform',
    userType: 'PLATFORM',
    anyPermission: ['platform.tenant.view'],
  },
  {
    to: '/platform/plans',
    label: 'Plans',
    icon: 'plans',
    section: 'Platform',
    userType: 'PLATFORM',
    anyPermission: ['platform.plan.configure', 'platform.tenant.create', 'platform.tenant.view'],
  },
  {
    to: '/system-status',
    label: 'System status',
    icon: 'status',
    section: 'Platform',
    userType: 'PLATFORM',
  },
];

export function visibleNavItems(user: HrmsUser, items: NavItem[] = NAV_ITEMS): NavItem[] {
  return items.filter(
    (item) =>
      (!item.userType || item.userType === user.userType) &&
      (!item.anyPermission?.length || item.anyPermission.some((p) => user.permissions.includes(p))),
  );
}

/** The menu entry for a path: the longest matching prefix ("/platform/tenants/123" → Tenants). */
export function activeNavItem(pathname: string, items: NavItem[]): NavItem | undefined {
  return items
    .filter((i) =>
      i.to === '/' ? pathname === '/' : pathname === i.to || pathname.startsWith(`${i.to}/`),
    )
    .sort((a, b) => b.to.length - a.to.length)[0];
}
