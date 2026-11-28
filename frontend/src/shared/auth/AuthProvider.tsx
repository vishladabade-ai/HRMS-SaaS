import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react';
import { onUnauthorized } from '@/shared/api/client';
import { logout as oidcLogout, startLogin } from './oidc';
import { getSession, onSessionChange, type HrmsUser } from './session';
import { AuthContext } from './useAuth';

function currentPath(): string {
  return `${window.location.pathname}${window.location.search}${window.location.hash}`;
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<HrmsUser | null>(() => getSession()?.user ?? null);
  const [expired, setExpired] = useState(false);

  useEffect(
    () =>
      onSessionChange((s) => {
        setUser(s?.user ?? null);
        if (s) setExpired(false);
      }),
    [],
  );

  useEffect(
    () =>
      onUnauthorized(() => {
        if (getSession()) setExpired(true);
      }),
    [],
  );

  // Mark the session expired when the access token's lifetime ends.
  useEffect(() => {
    const session = getSession();
    if (!session) return undefined;
    const timer = window.setTimeout(
      () => setExpired(true),
      Math.max(0, session.expiresAt - Date.now()),
    );
    return () => window.clearTimeout(timer);
  }, [user]);

  const login = useCallback((returnTo?: string) => startLogin(returnTo ?? currentPath()), []);
  const logout = useCallback(() => oidcLogout(), []);
  const hasPermission = useCallback(
    (...anyOf: string[]) =>
      anyOf.length === 0 || anyOf.some((p) => user?.permissions.includes(p) ?? false),
    [user],
  );

  const value = useMemo(
    () => ({ user, expired, login, logout, hasPermission }),
    [user, expired, login, logout, hasPermission],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
