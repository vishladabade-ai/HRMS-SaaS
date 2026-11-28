import { useAuth } from '@/shared/auth/useAuth';

export function HomePage() {
  const { user } = useAuth();
  if (!user) return null;
  const firstName = user.name.split(/\s+/)[0] ?? user.name;

  return (
    <>
      <h1 className="page-title">Welcome, {firstName}</h1>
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
