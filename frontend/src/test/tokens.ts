import { setSession, userFromTokens, type Session } from '@/shared/auth/session';

function base64UrlJson(value: unknown): string {
  const bytes = new TextEncoder().encode(JSON.stringify(value));
  let binary = '';
  for (const b of bytes) binary += String.fromCharCode(b);
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

/** Unsigned test JWT; the frontend only reads claims, the backend verifies signatures. */
export function fakeJwt(claims: Record<string, unknown>): string {
  return `${base64UrlJson({ alg: 'none' })}.${base64UrlJson(claims)}.sig`;
}

export const PLATFORM_CLAIMS = {
  sub: '0193f2c4-0000-7000-8000-000000000001',
  name: 'Product Owner',
  user_type: 'PLATFORM',
  roles: ['PLATFORM_OWNER'],
  perms: ['platform.tenant.view', 'platform.tenant.create'],
};

export const TENANT_CLAIMS = {
  sub: '0193f2c4-0000-7000-8000-000000000002',
  name: 'Meera Iyer',
  user_type: 'TENANT',
  tenant_id: '0193f2c4-0000-7000-8000-00000000000a',
  roles: ['ORG_ADMIN'],
  perms: ['org.settings.manage'],
};

export function signIn(
  claims: Record<string, unknown> = PLATFORM_CLAIMS,
  email = 'owner@hrms.local',
): Session {
  const accessToken = fakeJwt(claims);
  const idToken = fakeJwt({ sub: claims.sub, email, name: claims.name });
  const session: Session = {
    accessToken,
    idToken,
    expiresAt: Date.now() + 15 * 60_000,
    user: userFromTokens(accessToken, idToken),
  };
  setSession(session);
  return session;
}
