import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { HomePage } from '@/pages/HomePage';
import { api } from '@/shared/api/client';
import { AuthProvider } from '@/shared/auth/AuthProvider';
import { RequireAuth } from '@/shared/auth/RequireAuth';
import { setSession } from '@/shared/auth/session';
import { PLATFORM_CLAIMS, signIn, TENANT_CLAIMS } from '@/test/tokens';
import { AppShell } from './AppShell';
import { visibleNavItems, type NavItem } from './navigation';

function renderApp(path = '/') {
  return render(
    <AuthProvider>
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
    </AuthProvider>,
  );
}

describe('app shell', () => {
  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
    setSession(null);
    sessionStorage.clear();
  });

  it('asks a new visitor to sign in', () => {
    renderApp();
    expect(screen.getByRole('heading', { name: 'Sign in to HRMS' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Sign in' })).toBeEnabled();
  });

  it('shows the signed-in user and their menu', () => {
    signIn(PLATFORM_CLAIMS, 'owner@hrms.local');
    renderApp();

    expect(screen.getByRole('heading', { name: 'Welcome, Product' })).toBeInTheDocument();
    expect(screen.getAllByText('owner@hrms.local').length).toBeGreaterThan(0);
    const nav = screen.getByRole('navigation', { name: 'Main' });
    expect(within(nav).getByRole('link', { name: 'Home' })).toHaveClass('active');
    expect(within(nav).getByRole('link', { name: 'System status' })).toBeInTheDocument();
  });

  it('hides platform pages from organisation users', () => {
    signIn(TENANT_CLAIMS, 'meera@acme.local');
    renderApp();
    const nav = screen.getByRole('navigation', { name: 'Main' });
    expect(within(nav).queryByRole('link', { name: 'System status' })).not.toBeInTheDocument();
  });

  it('offers to sign in again when the API rejects the session', async () => {
    signIn();
    renderApp();
    expect(screen.queryByText(/session has expired/)).not.toBeInTheDocument();

    vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response('{}', { status: 401 }));
    await act(async () => {
      await api.get('/api/v1/anything').catch(() => undefined);
    });

    expect(screen.getByRole('alert')).toHaveTextContent('Your session has expired');
    expect(screen.getByRole('button', { name: 'Sign in again' })).toBeInTheDocument();
  });

  it('opens and closes the menu on small screens', () => {
    signIn();
    renderApp();
    const toggle = screen.getByRole('button', { name: 'Menu' });
    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute('aria-expanded', 'true');
    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute('aria-expanded', 'false');
  });
});

describe('navigation', () => {
  const items: NavItem[] = [
    { to: '/', label: 'Home', section: 'Main' },
    {
      to: '/tenants',
      label: 'Tenants',
      section: 'Platform',
      anyPermission: ['platform.tenant.view'],
    },
    {
      to: '/billing',
      label: 'Billing',
      section: 'Platform',
      anyPermission: ['platform.billing.view'],
    },
  ];

  it('shows only entries the user has a permission for', () => {
    const { user } = signIn(PLATFORM_CLAIMS);
    expect(visibleNavItems(user, items).map((i) => i.label)).toEqual(['Home', 'Tenants']);
    setSession(null);
  });
});
