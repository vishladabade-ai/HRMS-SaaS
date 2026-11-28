import { lazy, Suspense, type ReactNode } from 'react';
import { createBrowserRouter, RouterProvider, useRouteError } from 'react-router-dom';
import { PERMS } from '@/features/platform/api';
import { AuthCallbackPage } from '@/pages/AuthCallbackPage';
import { HomePage } from '@/pages/HomePage';
import { NotFoundPage } from '@/pages/NotFoundPage';
import { ROUTER_FUTURE } from '@/app/routerFuture';
import { AuthProvider } from '@/shared/auth/AuthProvider';
import { RequireAuth } from '@/shared/auth/RequireAuth';
import { RequirePermission } from '@/shared/auth/RequirePermission';
import { FullPageMessage } from '@/shared/ui/FullPageMessage';
import { ToastProvider } from '@/shared/ui/ToastProvider';
import { AppShell } from './shell/AppShell';

// Module pages load on demand (coding standards 12.5); each new module adds its routes here.
const SystemStatusPage = lazy(() =>
  import('@/pages/SystemStatusPage').then((m) => ({ default: m.SystemStatusPage })),
);
const TenantsPage = lazy(() =>
  import('@/features/platform/TenantsPage').then((m) => ({ default: m.TenantsPage })),
);
const RegisterTenantPage = lazy(() =>
  import('@/features/platform/RegisterTenantPage').then((m) => ({ default: m.RegisterTenantPage })),
);
const TenantDetailPage = lazy(() =>
  import('@/features/platform/TenantDetailPage').then((m) => ({ default: m.TenantDetailPage })),
);
const PlansPage = lazy(() =>
  import('@/features/platform/PlansPage').then((m) => ({ default: m.PlansPage })),
);

/** A lazily loaded page, shown only with one of the permissions. */
function guarded(page: ReactNode, anyOf: string[] = []) {
  const content = <Suspense fallback={<PageLoading />}>{page}</Suspense>;
  return anyOf.length ? <RequirePermission anyOf={anyOf}>{content}</RequirePermission> : content;
}

function PageLoading() {
  return <div className="spinner spinner--inline" role="progressbar" aria-label="Loading page" />;
}

/** Last resort when a page crashes: a message and a way out, never a blank screen. */
function RouteError() {
  const error = useRouteError();
  console.error(error);
  return (
    <FullPageMessage title="Something went wrong">
      <p className="muted">This page failed to load. Reload to try again.</p>
      <button
        type="button"
        className="button button--primary"
        onClick={() => window.location.reload()}
      >
        Reload
      </button>
    </FullPageMessage>
  );
}

const router = createBrowserRouter(
  [
    { path: '/auth/callback', element: <AuthCallbackPage />, errorElement: <RouteError /> },
    {
      path: '/',
      element: (
        <RequireAuth>
          <AppShell />
        </RequireAuth>
      ),
      errorElement: <RouteError />,
      children: [
        { index: true, element: <HomePage /> },
        { path: 'system-status', element: guarded(<SystemStatusPage />) },
        { path: 'platform/tenants', element: guarded(<TenantsPage />, [PERMS.tenantView]) },
        {
          path: 'platform/tenants/new',
          element: guarded(<RegisterTenantPage />, [PERMS.tenantCreate]),
        },
        {
          path: 'platform/tenants/:id',
          element: guarded(<TenantDetailPage />, [PERMS.tenantView]),
        },
        {
          path: 'platform/plans',
          element: guarded(<PlansPage />, [
            PERMS.planConfigure,
            PERMS.tenantCreate,
            PERMS.tenantView,
          ]),
        },
        { path: '*', element: <NotFoundPage /> },
      ],
    },
  ],
  { future: ROUTER_FUTURE },
);

export function App() {
  return (
    <AuthProvider>
      <ToastProvider>
        <RouterProvider router={router} future={{ v7_startTransition: true }} />
      </ToastProvider>
    </AuthProvider>
  );
}
