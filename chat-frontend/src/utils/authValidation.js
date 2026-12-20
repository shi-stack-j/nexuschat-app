/**
 * Shared frontend validation helpers mirroring backend authentication policies.
 * Backend validation remains authoritative for all requests (including libphonenumber).
 */

export const USER_ID_REGEX = /^[A-Za-z0-9_]{4,20}$/;
export const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
export const TOTP_CODE_REGEX = /^\d{6}$/;

export const validateUserId = (rawUserId) => {
  const value = typeof rawUserId === 'string' ? rawUserId.trim() : '';
  if (!value) return 'User ID is required.';
  if (value.length < 4 || value.length > 20) {
    return 'User ID must be between 4 and 20 characters.';
  }
  if (!USER_ID_REGEX.test(value)) {
    return 'User ID may contain only letters, numbers, and underscores.';
  }
  return null;
};

export const validateFullName = (rawName) => {
  const value = typeof rawName === 'string' ? rawName.trim() : '';
  if (!value) return 'Full name is required.';
  if (value.length > 100) return 'Full name must not exceed 100 characters.';
  return null;
};

export const normalizeEmail = (rawEmail) => {
  return typeof rawEmail === 'string' ? rawEmail.trim().toLowerCase() : '';
};

export const validateEmail = (rawEmail) => {
  const value = normalizeEmail(rawEmail);
  if (!value) return 'Email address is required.';
  if (value.length > 255) return 'Email address must not exceed 255 characters.';
  if (!EMAIL_REGEX.test(value)) return 'Please enter a valid email address.';
  return null;
};

export const validateIndianMobileInput = (rawPhone) => {
  const value = typeof rawPhone === 'string' ? rawPhone.trim() : '';
  if (!value) return 'Mobile number is required.';
  const compact = value.replace(/[\s\-()]+/g, '');
  if (!/^(?:\+?91)?[6-9]\d{9}$/.test(compact)) {
    return 'Please enter a valid Indian mobile number (e.g., 9876543210 or +919876543210).';
  }
  return null;
};

export const validatePasswordPolicy = (password, confirmPassword) => {
  if (!password || typeof password !== 'string') {
    return 'Password is required.';
  }
  if (password !== password.trim()) {
    return 'Password must not start or end with spaces.';
  }
  if (password.length < 4 || password.length > 72) {
    return 'Password must be between 4 and 72 characters.';
  }
  const hasUpper = /[A-Z]/.test(password);
  const hasLower = /[a-z]/.test(password);
  const hasDigit = /\d/.test(password);
  const hasSpecial = /[^A-Za-z0-9\s]/.test(password);
  if (!hasUpper || !hasLower || !hasDigit || !hasSpecial) {
    return 'Password must include at least one uppercase letter, one lowercase letter, one digit, and one special character.';
  }
  if (confirmPassword !== undefined && password !== confirmPassword) {
    return 'Password confirmation does not match.';
  }
  return null;
};

export const validateTotpCode = (rawCode) => {
  const value = typeof rawCode === 'string' ? rawCode.trim() : '';
  if (!TOTP_CODE_REGEX.test(value)) {
    return 'Enter the 6-digit code from Google Authenticator.';
  }
  return null;
};

export const validateRecoveryCodeInput = (rawCode) => {
  const normalized = typeof rawCode === 'string' ? rawCode.replace(/[\s-]+/g, '').toUpperCase() : '';
  if (normalized.length !== 12 || !/^[A-Z2-9]+$/.test(normalized)) {
    return 'Enter a valid recovery code (e.g., XXXX-XXXX-XXXX).';
  }
  return null;
};
