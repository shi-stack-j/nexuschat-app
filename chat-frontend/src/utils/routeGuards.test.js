import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import { isAccessJwtUnexpired, decodeJwtPayload } from './jwtUtils.js';
import {
  AUTH_STATUS,
  getSafeRedirectPath,
  resolveGuestRouteAction,
  resolveProtectedRouteAction,
} from './routeGuards.js';

const toBase64Url = (obj) => {
  const json = JSON.stringify(obj);
  return globalThis.btoa(json).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
};

const makeJwt = (payload) => `${toBase64Url({ alg: 'HS256', typ: 'JWT' })}.${toBase64Url(payload)}.signature`;

describe('jwtUtils', () => {
  const now = 1_800_000_000;

  it('accepts valid unexpired ACCESS token and legacy token without purpose', () => {
    const access = makeJwt({ sub: 'alice', purpose: 'ACCESS', exp: now + 600 });
    const legacy = makeJwt({ sub: 'alice', exp: now + 600 });
    assert.equal(isAccessJwtUnexpired(access, now), true);
    assert.equal(isAccessJwtUnexpired(legacy, now), true);
    assert.equal(decodeJwtPayload(access).sub, 'alice');
  });

  it('rejects expired, malformed, missing-sub, missing-exp, and enrollment tokens', () => {
    assert.equal(isAccessJwtUnexpired(null, now), false);
    assert.equal(isAccessJwtUnexpired('not-a-jwt', now), false);
    assert.equal(isAccessJwtUnexpired(makeJwt({ sub: 'alice', exp: now - 1 }), now), false);
    assert.equal(isAccessJwtUnexpired(makeJwt({ sub: 'alice', purpose: 'TOTP_ENROLLMENT', exp: now + 600 }), now), false);
    assert.equal(isAccessJwtUnexpired(makeJwt({ exp: now + 600 }), now), false);
    assert.equal(isAccessJwtUnexpired(makeJwt({ sub: 'alice' }), now), false);
  });
});

describe('routeGuards', () => {
  it('enforces ProtectedRoute actions for all 3 auth states', () => {
    assert.equal(resolveProtectedRouteAction(AUTH_STATUS.INITIALIZING), 'WAIT');
    assert.equal(resolveProtectedRouteAction(AUTH_STATUS.AUTHENTICATED), 'ALLOW');
    assert.equal(resolveProtectedRouteAction(AUTH_STATUS.UNAUTHENTICATED), 'REDIRECT_LOGIN');
  });

  it('enforces GuestRoute actions for / /login /signup /register /forgot-password', () => {
    assert.equal(resolveGuestRouteAction(AUTH_STATUS.INITIALIZING), 'WAIT');
    assert.equal(resolveGuestRouteAction(AUTH_STATUS.AUTHENTICATED), 'REDIRECT_APP');
    assert.equal(resolveGuestRouteAction(AUTH_STATUS.UNAUTHENTICATED), 'ALLOW');
  });

  it('sanitizes redirect targets to prevent open redirects and redirect loops', () => {
    assert.equal(getSafeRedirectPath('/chat'), '/chat');
    assert.equal(getSafeRedirectPath('/chat?user=bob'), '/chat?user=bob');
    assert.equal(getSafeRedirectPath('/'), '/chat');
    assert.equal(getSafeRedirectPath('/login'), '/chat');
    assert.equal(getSafeRedirectPath('/signup'), '/chat');
    assert.equal(getSafeRedirectPath('/register'), '/chat');
    assert.equal(getSafeRedirectPath('/forgot-password'), '/chat');
    assert.equal(getSafeRedirectPath('https://evil.example'), '/chat');
    assert.equal(getSafeRedirectPath('//evil.example'), '/chat');
    assert.equal(getSafeRedirectPath('\\\\evil'), '/chat');
  });
});
