import { useSearchParams } from 'react-router-dom';
import { useAuth } from '@/shared/auth/useAuth';

export function HomePage() {
  const { user } = useAuth();
  const [params, setParams] = useSearchParams();
  if (!user) return null;
  const firstName = user.name.split(/\s+/)[0] ?? user.name;
  const justActivated = params.has('welcome');

  return (
    <>
      <h1 className="page-title">Welcome, {firstName}</h1>
      {justActivated && (
        <div className="alert alert--success" role="status">
          <span>
            Your account is ready. Next time, sign in with {user.email ?? 'your email'} and your new
            password.
          </span>
          <button
            type="button"
            className="button button--ghost"
            onClick={() => setParams({}, { replace: true })}
          >
            Dismiss
          </button>
        </div>
      )}
      <section className="card" aria-labelledby="account-heading">
        <h2 id="account-heading">Your account</h2>
        <dl className="details">
          <dt>Account type</dt>
          <dd>{user.userType === 'PLATFORM' ? 'Platform (HRMS operator)' : 'Organisation user'}</dd>
          {user.email && (
            <>
              <dt>Email</dt>
              <dd>{user.email}</dd>
            </>
          )}
          {user.tenantId && (
            <>
              <dt>Organisation ID</dt>
              <dd>
                <code>{user.tenantId}</code>
              </dd>
            </>
          )}
          <dt>Roles</dt>
          <dd>{user.roles.length ? user.roles.join(', ') : 'None'}</dd>
          <dt>Permissions</dt>
          <dd>{user.permissions.length}</dd>
        </dl>
      </section>
    </>
  );
}
