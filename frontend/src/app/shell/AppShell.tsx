import { useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '@/shared/auth/useAuth';
import { visibleNavItems, type NavItem } from './navigation';

function initials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  const letters =
    parts.length > 1 ? [parts[0]?.[0], parts[parts.length - 1]?.[0]] : [parts[0]?.[0]];
  return letters.join('').toUpperCase() || '?';
}

function groupBySection(items: NavItem[]): [string, NavItem[]][] {
  const groups = new Map<string, NavItem[]>();
  for (const item of items) groups.set(item.section, [...(groups.get(item.section) ?? []), item]);
  return [...groups.entries()];
}

/** Layout for every signed-in page: top bar, permission-filtered side menu and the page. */
export function AppShell() {
  const { user, expired, login, logout } = useAuth();
  const location = useLocation();
  const [menuOpen, setMenuOpen] = useState(false);

  // Close the mobile menu after navigating.
  useEffect(() => setMenuOpen(false), [location.pathname]);

  if (!user) return null; // RequireAuth renders the shell only for a signed-in user
  const sections = groupBySection(visibleNavItems(user));

  return (
    <div className="shell">
      <a className="skip-link" href="#main">
        Skip to content
      </a>
      <header className="topbar">
        <button
          type="button"
          className="topbar__menu-button"
          aria-label="Menu"
          aria-expanded={menuOpen}
          aria-controls="sidenav"
          onClick={() => setMenuOpen((open) => !open)}
        >
          <span aria-hidden="true">☰</span>
        </button>
        <span className="brand">HRMS</span>
        <span className="topbar__context">
          {user.userType === 'PLATFORM' ? 'Platform administration' : 'Organisation'}
        </span>
        <div className="topbar__user">
          <span className="avatar" aria-hidden="true">
            {initials(user.name)}
          </span>
          <span className="topbar__user-text">
            <span className="topbar__user-name">{user.name}</span>
            {user.email && <span className="topbar__user-email">{user.email}</span>}
          </span>
          <button type="button" className="button button--ghost" onClick={logout}>
            Sign out
          </button>
        </div>
      </header>

      {expired && (
        <div className="banner banner--warning" role="alert">
          <span>Your session has expired. Sign in again to continue; you stay on this page.</span>
          <button type="button" className="button button--primary" onClick={() => void login()}>
            Sign in again
          </button>
        </div>
      )}

      <div className="shell__body">
        <nav
          id="sidenav"
          className={`sidenav${menuOpen ? ' sidenav--open' : ''}`}
          aria-label="Main"
        >
          {sections.map(([section, items]) => (
            <div key={section} className="sidenav__section">
              <div className="sidenav__heading">{section}</div>
              <ul>
                {items.map((item) => (
                  <li key={item.to}>
                    <NavLink to={item.to} end={item.to === '/'} className="sidenav__link">
                      {item.label}
                    </NavLink>
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </nav>
        <main id="main" className="content" tabIndex={-1}>
          <Outlet />
        </main>
      </div>
    </div>
  );
}
