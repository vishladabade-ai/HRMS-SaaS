import { Link } from 'react-router-dom';

export function NotFoundPage() {
  return (
    <section className="empty-state">
      <h1 className="page-title">Page not found</h1>
      <p className="muted">The page you opened does not exist or has moved.</p>
      <Link className="button button--primary" to="/">
        Go to Home
      </Link>
    </section>
  );
}
