import { parseApiErrorResponse, normalizeApiError } from '../utils/apiError.js';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/chat-app/v1';

/**
 * Handles HTTP response validation and parses body/errors.
 */
const handleResponse = async (response, endpoint = '') => {
  if (!response.ok) {
    throw await parseApiErrorResponse(response, endpoint);
  }

  const contentType = response.headers.get('content-type');
  if (contentType && contentType.includes('application/json')) {
    return await response.json();
  }
  return await response.text();
};

class AuthService {
  /**
   * Initializes registration and returns pending TOTP enrollment data (QR code + manual key).
   * POST /auth/register
   */
  register = async (registerData) => {
    const endpoint = '/auth/register';
    try {
      const response = await fetch(`${API_BASE_URL}${endpoint}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(registerData),
      });
      return await handleResponse(response, endpoint);
    } catch (error) {
      throw normalizeApiError(error, { endpoint });
    }
  };

  /**
   * Confirms initial registration Google Authenticator code and activates the account.
   * POST /auth/totp/confirm
   */
  confirmRegistrationTotp = async (enrollmentToken, totpCode) => {
    const endpoint = '/auth/totp/confirm';
    try {
      const response = await fetch(`${API_BASE_URL}${endpoint}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ enrollmentToken, totpCode }),
      });
      return await handleResponse(response, endpoint);
    } catch (error) {
      throw normalizeApiError(error, { endpoint });
    }
  };

  /**
   * Logs in an existing user (supports User ID or email) and returns JWT token.
   * POST /auth/login
   */
  login = async (credentials) => {
    const endpoint = '/auth/login';
    try {
      const response = await fetch(`${API_BASE_URL}${endpoint}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(credentials),
      });
      return await handleResponse(response, endpoint);
    } catch (error) {
      throw normalizeApiError(error, { endpoint });
    }
  };

  /**
   * Initiates forgot-password reset flow (anti-enumeration generic response).
   * POST /auth/password-reset/initiate
   */
  initiatePasswordReset = async (identifier) => {
    const endpoint = '/auth/password-reset/initiate';
    try {
      const response = await fetch(`${API_BASE_URL}${endpoint}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ identifier }),
      });
      return await handleResponse(response, endpoint);
    } catch (error) {
      throw normalizeApiError(error, { endpoint });
    }
  };

  /**
   * Completes password reset using either a fresh TOTP code or a single-use recovery code.
   * POST /auth/password-reset/complete
   */
  completePasswordReset = async (payload) => {
    const endpoint = '/auth/password-reset/complete';
    try {
      const response = await fetch(`${API_BASE_URL}${endpoint}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      });
      return await handleResponse(response, endpoint);
    } catch (error) {
      throw normalizeApiError(error, { endpoint });
    }
  };

  /**
   * Checks backend system health.
   * GET /auth/health
   */
  healthCheck = async () => {
    const endpoint = '/auth/health';
    try {
      const response = await fetch(`${API_BASE_URL}${endpoint}`, { method: 'GET' });
      return await handleResponse(response, endpoint);
    } catch (error) {
      throw normalizeApiError(error, { endpoint });
    }
  };
}

const authService = new AuthService();
export default authService;
