import { lazy, Suspense } from 'react';
import { createBrowserRouter, RouterProvider, useRouteError } from 'react-router-dom';
import { AuthCallbackPage } from '@/pages/AuthCallbackPage';
import { HomePage } from '@/pages/HomePage';
import { NotFoundPage } from '@/pages/NotFoundPage';
import { AuthProvider } from '@/shared/auth/AuthProvider';
import { RequireAuth } from '@/shared/auth/RequireAuth';
import { FullPageMessage } from '@/shared/ui/FullPageMessage';
import { AppShell } from './shell/AppShell';

// Module pages load on demand (coding standards 12.5); each new module adds its routes here.
const SystemStatusPage = lazy(() =>
  import('@/pages/SystemStatusPage').then((m) => ({ default: m.SystemStatusPage })),
);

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

const router = createBrowserRouter([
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
      {
        path: 'system-status',
        element: (
          <Suspense fallback={<PageLoading />}>
            <SystemStatusPage />
          </Suspense>
        ),
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
]);

export function App() {
  return (
    <AuthProvider>
      <RouterProvider router={router} />
    </AuthProvider>
  );
}
