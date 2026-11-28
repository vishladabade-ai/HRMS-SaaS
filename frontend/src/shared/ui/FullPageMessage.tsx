import type { ReactNode } from 'react';

interface Props {
  title: string;
  children?: ReactNode;
  /** Shows a spinner and marks the region busy for screen readers. */
  busy?: boolean;
}

/** Centered card for sign-in, loading and error screens outside the app shell. */
export function FullPageMessage({ title, children, busy = false }: Props) {
  return (
    <main className="full-page">
      <section className="full-page__card" aria-busy={busy}>
        <div className="brand brand--large" aria-hidden="true">
          HRMS
        </div>
        {busy && <div className="spinner" role="progressbar" aria-label={title} />}
        <h1>{title}</h1>
        {children}
      </section>
    </main>
  );
}
