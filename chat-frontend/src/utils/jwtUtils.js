/**
 * Client-side JWT shape, purpose, and expiration helpers.
 * NOTE: Client-side decoding is strictly for UX/routing lifecycle decisions —
 * cryptographic signature verification is always enforced by the backend.
 */

const base64UrlDecode = (segment) => {
  const padded = segment
    .replace(/-/g, '+')
    .replace(/_/g, '/')
    .padEnd(Math.ceil(segment.length / 4) * 4, '=');

  if (typeof globalThis.atob === 'function') {
    return globalThis.atob(padded);
  }
  throw new Error('Base64 decoder unavailable');
};

export const decodeJwtPayload = (token) => {
  if (!token || typeof token !== 'string') return null;
  const parts = token.split('.');
  if (parts.length !== 3 || !parts[0] || !parts[1] || !parts[2]) {
    return null;
  }
  try {
    const json = base64UrlDecode(parts[1]);
    const payload = JSON.parse(json);
    if (!payload || typeof payload !== 'object' || Array.isArray(payload)) {
      return null;
    }
    return payload;
  } catch {
    return null;
  }
};

export const isAccessJwtUnexpired = (token, nowSeconds = Math.floor(Date.now() / 1000)) => {
  const payload = decodeJwtPayload(token);
  if (!payload) return false;
  if (typeof payload.sub !== 'string' || payload.sub.trim().length === 0) {
    return false;
  }
  // Reject non-access tokens (e.g., TOTP_ENROLLMENT tokens)
  if (payload.purpose !== undefined && payload.purpose !== null && payload.purpose !== 'ACCESS') {
    return false;
  }
  if (typeof payload.exp !== 'number' || !Number.isFinite(payload.exp)) {
    return false;
  }
  return payload.exp > nowSeconds;
};
