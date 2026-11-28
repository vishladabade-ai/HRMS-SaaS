import { useState } from 'react';
import { useAuth } from '@/shared/auth/useAuth';
import { FullPageMessage } from '@/shared/ui/FullPageMessage';

export function SignInPage({ error }: { error?: string }) {
  const { login } = useAuth();
  const [starting, setStarting] = useState(false);
  const [startError, setStartError] = useState<string | null>(null);

  const signIn = () => {
    setStarting(true);
    setStartError(null);
    // On success the browser leaves the page; only a failure comes back here.
    login().catch(() => {
      setStarting(false);
      setStartError('Could not start sign-in. Please try again.');
    });
  };

  const message = startError ?? error;
  return (
    <FullPageMessage title="Sign in to HRMS">
      <p className="muted">Use your work email and password.</p>
      {message && (
        <p className="alert alert--error" role="alert">
          {message}
        </p>
      )}
      <button type="button" className="button button--primary" onClick={signIn} disabled={starting}>
        {starting ? 'Redirecting…' : 'Sign in'}
      </button>
    </FullPageMessage>
  );
}
