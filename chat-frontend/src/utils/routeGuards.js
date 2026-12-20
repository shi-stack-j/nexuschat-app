/**
 * Pure route-guard decision helpers for unit testing and consistent routing logic.
 */

export const AUTH_STATUS = Object.freeze({
  INITIALIZING: 'INITIALIZING',
  AUTHENTICATED: 'AUTHENTICATED',
  UNAUTHENTICATED: 'UNAUTHENTICATED',
});

export const getSafeRedirectPath = (candidate, fallback = '/chat') => {
  if (typeof candidate !== 'string') return fallback;
  const trimmed = candidate.trim();
  if (!trimmed.startsWith('/') || trimmed.startsWith('//') || trimmed.includes('\\')) {
    return fallback;
  }
  // Never redirect back into guest-only routes after authentication
  const guestPaths = new Set(['/', '/login', '/signup', '/register', '/forgot-password']);
  const pathOnly = trimmed.split('?')[0].split('#')[0];
  if (guestPaths.has(pathOnly)) {
    return fallback;
  }
  return trimmed;
};

export const resolveProtectedRouteAction = (authStatus) => {
  if (authStatus === AUTH_STATUS.INITIALIZING) return 'WAIT';
  if (authStatus === AUTH_STATUS.AUTHENTICATED) return 'ALLOW';
  return 'REDIRECT_LOGIN';
};

export const resolveGuestRouteAction = (authStatus) => {
  if (authStatus === AUTH_STATUS.INITIALIZING) return 'WAIT';
  if (authStatus === AUTH_STATUS.AUTHENTICATED) return 'REDIRECT_APP';
  return 'ALLOW';
};
