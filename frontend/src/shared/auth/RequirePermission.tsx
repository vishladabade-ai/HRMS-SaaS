import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from './useAuth';

/** Shows a page only to users with one of the permissions; others see a clear 403 message. */
export function RequirePermission({ anyOf, children }: { anyOf: string[]; children: ReactNode }) {
  const { hasPermission } = useAuth();
  if (hasPermission(...anyOf)) return <>{children}</>;
  return (
    <section className="empty-state">
      <h1 className="page-title">No access</h1>
      <p className="muted">
        You do not have permission to open this page. Ask an administrator if you need it.
      </p>
      <Link className="button button--primary" to="/">
        Go to Home
      </Link>
    </section>
  );
}
