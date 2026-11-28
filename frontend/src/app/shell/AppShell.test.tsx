import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { Providers } from '@/app/Providers';
import { HomePage } from '@/pages/HomePage';
import { api } from '@/shared/api/client';
import { RequireAuth } from '@/shared/auth/RequireAuth';
import { setSession } from '@/shared/auth/session';
import { desktopScreen, phoneScreen } from '@/test/screen';
import { PLATFORM_CLAIMS, signIn, TENANT_CLAIMS } from '@/test/tokens';
import { AppShell } from './AppShell';
import { activeNavItem, NAV_ITEMS, visibleNavItems, type NavItem } from './navigation';

/** Dashboard counts: every list call answers with a total of 3. */
function mockCounts() {
  vi.spyOn(globalThis, 'fetch').mockImplementation(
    async () =>
      new Response(
        JSON.stringify({ data: [], meta: { page: 0, size: 1, totalElements: 3, totalPages: 3 } }),
        { status: 200, headers: { 'Content-Type': 'application/json' } },
      ),
  );
}

function renderApp(path = '/') {
  return render(
    <Providers>
      <MemoryRouter
        initialEntries={[path]}
        future={{ v7_startTransition: true, v7_relativeSplatPath: true }}
      >
        <Routes>
          <Route
            path="/"
            element={
              <RequireAuth>
                <AppShell />
              </RequireAuth>
            }
          >
            <Route index element={<HomePage />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </Providers>,
  );
}

const menuLabels = () => screen.queryAllByRole('menuitem').map((m) => m.textContent?.trim() ?? '');

describe('app shell', () => {
  beforeEach(() => desktopScreen());
  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
    setSession(null);
    sessionStorage.clear();
    localStorage.clear();
    phoneScreen();
  });

  it('asks a new visitor to sign in', () => {
    renderApp();
    expect(screen.getByRole('heading', { name: 'Sign in to HRMS' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Sign in$/ })).toBeEnabled();
  });

  it('shows the signed-in user, their menu and the platform dashboard', async () => {
    mockCounts();
    signIn(PLATFORM_CLAIMS, 'owner@hrms.local');
    renderApp();

    expect(screen.getByRole('heading', { name: 'Welcome, Product' })).toBeInTheDocument();
    expect(menuLabels()).toEqual(['Home', 'Tenants', 'Plans', 'System status']);
    expect(screen.getByRole('menuitem', { name: /Home/ })).toHaveClass('ant-menu-item-selected');
    expect(await screen.findAllByText('3')).toHaveLength(4); // all, active, trial, suspended
  });

  it('hides platform pages from organisation users', () => {
    signIn(TENANT_CLAIMS, 'meera@acme.local');
    renderApp();
    expect(menuLabels()).toEqual(['Home']);
    expect(screen.queryByText('All tenants')).not.toBeInTheDocument();
  });

  it('collapses the sidebar and remembers it', () => {
    signIn(TENANT_CLAIMS);
    renderApp();
    fireEvent.click(screen.getByRole('button', { name: 'Collapse menu' }));
    expect(screen.getByRole('button', { name: 'Expand menu' })).toHaveAttribute(
      'aria-expanded',
      'false',
    );
    expect(localStorage.getItem('hrms.sider.collapsed')).toBe('1');
  });

  it('signs out from the account menu', async () => {
    signIn(TENANT_CLAIMS, 'meera@acme.local');
    const assign = vi.fn();
    vi.spyOn(window, 'location', 'get').mockReturnValue({ ...window.location, assign } as Location);
    renderApp();

    fireEvent.click(screen.getByRole('button', { name: 'Account menu' }));
    fireEvent.click(await screen.findByText('Sign out'));

    expect(new URL(assign.mock.calls[0]?.[0] as string).pathname).toBe('/connect/logout');
  });

  it('offers to sign in again when the API rejects the session', async () => {
    signIn(TENANT_CLAIMS);
    renderApp();
    expect(screen.queryByText(/session has expired/)).not.toBeInTheDocument();

    vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response('{}', { status: 401 }));
    await act(async () => {
      await api.get('/api/v1/anything').catch(() => undefined);
    });

    expect(screen.getByRole('alert')).toHaveTextContent('Your session has expired');
    expect(screen.getByRole('button', { name: 'Sign in again' })).toBeInTheDocument();
  });

  it('signs a newly activated user in without the sign-in screen', async () => {
    const assign = vi.fn();
    vi.spyOn(window, 'location', 'get').mockReturnValue({ ...window.location, assign } as Location);
    renderApp('/?welcome=1');

    expect(screen.getByRole('heading', { name: 'Signing you in…' })).toBeInTheDocument();
    await vi.waitFor(() => expect(assign).toHaveBeenCalled());
    expect(new URL(assign.mock.calls[0]?.[0] as string).pathname).toBe('/oauth2/authorize');
    const pending = JSON.parse(sessionStorage.getItem('hrms.oauth.pending') ?? '{}') as {
      returnTo?: string;
    };
    expect(pending.returnTo).toBe('/?welcome=1');
  });

  it('greets a newly activated user once they are in', async () => {
    signIn(TENANT_CLAIMS, 'meera@acme.local');
    renderApp('/?welcome=1');
    const note = screen.getByRole('status');
    expect(note).toHaveTextContent('Your account is ready');
    fireEvent.click(within(note).getByRole('button', { name: /close/i }));
    await waitFor(() =>
      expect(screen.queryByText('Your account is ready')).not.toBeInTheDocument(),
    );
  });

  it('uses a drawer menu on phones', async () => {
    phoneScreen();
    signIn(TENANT_CLAIMS);
    renderApp();
    expect(menuLabels()).toEqual([]); // no sidebar
    fireEvent.click(screen.getByRole('button', { name: 'Open menu' }));
    await waitFor(() => expect(menuLabels()).toEqual(['Home']));
  });
});

describe('navigation', () => {
  const items: NavItem[] = [
    { to: '/', label: 'Home', icon: 'home', section: 'Main' },
    {
      to: '/tenants',
      label: 'Tenants',
      icon: 'tenants',
      section: 'Platform',
      anyPermission: ['platform.tenant.view'],
    },
    {
      to: '/billing',
      label: 'Billing',
      icon: 'plans',
      section: 'Platform',
      anyPermission: ['platform.billing.view'],
    },
  ];

  it('shows only entries the user has a permission for', () => {
    const { user } = signIn(PLATFORM_CLAIMS);
    expect(visibleNavItems(user, items).map((i) => i.label)).toEqual(['Home', 'Tenants']);
    setSession(null);
  });

  it('highlights the section of nested pages', () => {
    expect(activeNavItem('/platform/tenants/123', NAV_ITEMS)?.label).toBe('Tenants');
    expect(activeNavItem('/platform/tenants', NAV_ITEMS)?.label).toBe('Tenants');
    expect(activeNavItem('/', NAV_ITEMS)?.label).toBe('Home');
    expect(activeNavItem('/platform/tenantsx', NAV_ITEMS)).toBeUndefined();
  });
});
