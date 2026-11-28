import { useEffect, useState, type ReactNode } from 'react';
import { useLocation } from 'react-router-dom';
import { SignInPage } from '@/pages/SignInPage';
import { FullPageMessage } from '@/shared/ui/FullPageMessage';
import { useAuth } from './useAuth';
import { wasSignedIn } from './session';

/**
 * Shows the app only to a signed-in user. After a page reload (tokens are in memory only) it signs
 * the user in again silently: identity-service still has their session, so no password is asked.
 */
export function RequireAuth({ children }: { children: ReactNode }) {
  const { user, login } = useAuth();
  const location = useLocation();
  const [silent] = useState(() => !user && wasSignedIn());
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    if (!user && silent) {
      login(`${location.pathname}${location.search}${location.hash}`).catch(() => setFailed(true));
    }
    // Run once on entry; later navigation happens while signed in.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  if (user) return <>{children}</>;
  if (silent && !failed) return <FullPageMessage title="Signing you in…" busy />;
  return <SignInPage />;
}
