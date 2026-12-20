/**
 * Centralized API error normalization, extraction, and sanitization utility.
 *
 * Works with:
 * - Native fetch Response objects (used by apiClient.js and authService.js)
 * - Axios-style error objects ({ response: { data, status }, code, request, config })
 * - Network / timeout / abort errors
 * - Plain Error objects and raw backend payloads
 */

const GENERIC_FALLBACKS = new Set([
  'api request failed.',
  'api request failed',
  'request failed',
  'request failed.',
  'error',
  'failed',
]);

const GENERIC_HTTP_PHRASES = new Set([
  'bad request',
  'unauthorized',
  'forbidden',
  'not found',
  'method not allowed',
  'conflict',
  'payload too large',
  'content too large',
  'unsupported media type',
  'unprocessable entity',
  'too many requests',
  'internal server error',
  'bad gateway',
  'service unavailable',
  'gateway timeout',
]);

const DUPLICATE_PATTERN =
  /duplicate entry|unique constraint|unique index|sqlintegrityconstraintviolationexception|constraint\s+violation|already\s+(?:exists|registered|taken)|for key\s+['`"]|uk_[a-z0-9_]+/i;

const INTERNAL_ERROR_PATTERNS = [
  /\b(select\s+.+\s+from|insert\s+into|update\s+\w+\s+set|delete\s+from)\b/i,
  /\b(sqlintegrityconstraintviolationexception|dataintegrityviolationexception|sqlexception|hibernateexception|psqlexception|badsqlgrammarexception|constraintviolationexception|nullpointerexception|runtimeexception|illegalargumentexception|illegalstateexception|classcastexception|http\w+exception)\b/i,
  /\b(java|javax|jakarta|org\.springframework|org\.hibernate|com\.mysql|com\.shiv)\.[a-z0-9_.$]+/i,
  /\bat\s+[\w.$]+\([\w.]+:\d+\)/,
  /could not execute statement|prepared statement|sqlstate|jdbc:|for key\s+['`"]|column\s+['`"][^'`"]+['`"]|table\s+['`"][^'`"]+['`"]|foreign key constraint|stack\s*trace|org\.apache\./i,
  /^\s*(<!doctype\s+html|<html\b)/i,
  /\b(user_en|conversation_en|conversation_visibility_en|message_delivery|message_reaction_en|message_visibility_en|online_presence_en|user_blocks|media_en)\b/i,
];

export class ApiError extends Error {
  constructor(message, { status = null, type = 'http', code = null, details = null, cause = undefined } = {}) {
    super(message, cause !== undefined ? { cause } : undefined);
    this.name = 'ApiError';
    this.status = status;
    this.type = type;
    this.code = code;
    this.details = details;
  }
}

const normalizeWhitespace = (value) => String(value).replace(/\s+/g, ' ').trim();

const isGenericMessage = (msg) => {
  const lower = msg.toLowerCase();
  return GENERIC_FALLBACKS.has(lower) || GENERIC_HTTP_PHRASES.has(lower);
};

export const looksLikeInternalError = (text) => {
  if (!text || typeof text !== 'string') return false;
  return INTERNAL_ERROR_PATTERNS.some((pattern) => pattern.test(text));
};

/**
 * Maps known unique/duplicate constraint errors to user-friendly messages
 * without exposing raw SQL, constraint names, or table names.
 */
export const mapDuplicateConstraintMessage = (rawText, endpoint = '') => {
  if (!rawText || !DUPLICATE_PATTERN.test(rawText)) {
    return null;
  }

  const lowerText = rawText.toLowerCase();
  const lowerEndpoint = String(endpoint || '').toLowerCase();

  if (
    lowerEndpoint.includes('/auth/register') ||
    lowerText.includes('user_en') ||
    lowerText.includes('uk_user_en') ||
    lowerText.includes('user_id') ||
    lowerText.includes('userid') ||
    lowerText.includes('already registered')
  ) {
    return 'This user ID is already registered.';
  }

  if (
    lowerEndpoint.includes('/conversation') ||
    lowerText.includes('conversation_en') ||
    lowerText.includes('uk_conversation')
  ) {
    return 'This conversation already exists.';
  }

  if (
    lowerEndpoint.includes('/reaction') ||
    lowerText.includes('message_reaction') ||
    lowerText.includes('uk_message_reaction')
  ) {
    return 'You have already reacted to this message.';
  }

  if (
    lowerEndpoint.includes('/userblock') ||
    lowerText.includes('user_blocks') ||
    lowerText.includes('uk_blocker_blocked')
  ) {
    return 'This user is already blocked.';
  }

  if (
    lowerEndpoint.includes('/media') ||
    lowerText.includes('media_en') ||
    lowerText.includes('storage_key')
  ) {
    return 'This media file already exists.';
  }

  if (lowerText.includes('already exists') && !looksLikeInternalError(rawText)) {
    return normalizeWhitespace(rawText);
  }

  return 'This record already exists.';
};

export const getStatusFallbackMessage = (status, fallback = null) => {
  switch (status) {
    case 400:
    case 422:
      return fallback || 'Invalid request. Please check your input and try again.';
    case 401:
      return 'Invalid credentials or your session has expired. Please sign in again.';
    case 403:
      return 'You do not have permission to perform this action.';
    case 404:
      return fallback || 'The requested resource was not found.';
    case 408:
      return 'Request timed out. Please try again.';
    case 409:
      return fallback || 'This action conflicts with existing data.';
    case 413:
      return 'The uploaded file is too large.';
    case 415:
      return 'This file type is not supported.';
    case 429:
      return 'Too many requests. Please wait a moment and try again.';
    default:
      if (status >= 500) {
        return 'Something went wrong on the server. Please try again later.';
      }
      return fallback || 'Something went wrong. Please try again.';
  }
};

/**
 * Extracts validation messages from `errors` (array of strings, array of objects, or key-value map).
 */
export const extractValidationErrors = (errors) => {
  if (!errors) return [];

  const items = [];
  if (Array.isArray(errors)) {
    for (const entry of errors) {
      if (typeof entry === 'string') {
        const cleaned = normalizeWhitespace(entry);
        if (cleaned) items.push(cleaned);
      } else if (entry && typeof entry === 'object') {
        const msg = entry.defaultMessage || entry.message || entry.reason || entry.detail;
        if (typeof msg === 'string' && msg.trim()) {
          items.push(normalizeWhitespace(msg));
        }
      }
    }
  } else if (typeof errors === 'object') {
    for (const val of Object.values(errors)) {
      if (typeof val === 'string' && val.trim()) {
        items.push(normalizeWhitespace(val));
      } else if (Array.isArray(val)) {
        items.push(...extractValidationErrors(val));
      } else if (val && typeof val === 'object') {
        const nested = val.defaultMessage || val.message || val.reason || val.detail;
        if (typeof nested === 'string' && nested.trim()) {
          items.push(normalizeWhitespace(nested));
        }
      }
    }
  }

  return Array.from(new Set(items));
};

/**
 * Extracts the best candidate raw message and optional validation detail list
 * from a parsed or raw backend response body (`response.data`).
 */
export const extractMessageFromData = (data) => {
  if (data === null || data === undefined) {
    return { rawMessage: null, details: null };
  }

  if (typeof data === 'string') {
    const trimmed = data.trim();
    if (!trimmed) {
      return { rawMessage: null, details: null };
    }
    if ((trimmed.startsWith('{') && trimmed.endsWith('}')) || (trimmed.startsWith('[') && trimmed.endsWith(']'))) {
      try {
        return extractMessageFromData(JSON.parse(trimmed));
      } catch {
        // Not valid JSON; treat as plain text message
      }
    }
    return { rawMessage: trimmed, details: null };
  }

  if (Array.isArray(data)) {
    const details = extractValidationErrors(data);
    return {
      rawMessage: details.length > 0 ? details.join('; ') : null,
      details: details.length > 0 ? details : null,
    };
  }

  if (typeof data === 'object') {
    const details = extractValidationErrors(data.errors);
    if (details.length > 0) {
      const safeDetails = details.filter((item) => !looksLikeInternalError(item));
      if (safeDetails.length > 0) {
        return {
          rawMessage: safeDetails.join('; '),
          details: safeDetails,
        };
      }
    }

    const candidates = [
      data.message,
      data.errorMessage,
      data.detail,
      typeof data.error === 'string' ? data.error : data.error?.message,
    ];

    for (const candidate of candidates) {
      if (typeof candidate === 'string' && candidate.trim()) {
        const cleaned = normalizeWhitespace(candidate);
        if (!isGenericMessage(cleaned)) {
          return { rawMessage: cleaned, details: details.length > 0 ? details : null };
        }
      }
    }

    // Check if an error phrase was present even when generic (handled with status fallback later)
    for (const candidate of candidates) {
      if (typeof candidate === 'string' && candidate.trim()) {
        return { rawMessage: normalizeWhitespace(candidate), details: details.length > 0 ? details : null };
      }
    }
  }

  return { rawMessage: null, details: null };
};

/**
 * Sanitizes a raw backend error string so SQL, table names, stack traces,
 * and generic placeholders are replaced with friendly user-facing messages.
 */
export const sanitizeErrorMessage = (rawMessage, { status = null, endpoint = '', fallback = null } = {}) => {
  if (typeof rawMessage === 'string' && rawMessage.trim()) {
    const trimmed = normalizeWhitespace(rawMessage);

    // 1. Friendly duplicate unique-constraint mapping takes priority over generic SQL redaction
    const duplicateMessage = mapDuplicateConstraintMessage(trimmed, endpoint);
    if (duplicateMessage) {
      return duplicateMessage;
    }

    // 2. Strip raw SQL, DB internals, Java exception names, stack traces, and HTML error pages
    if (looksLikeInternalError(trimmed)) {
      return getStatusFallbackMessage(status, fallback);
    }

    // 3. Do not surface generic placeholders like "Request Failed" or "Internal Server Error"
    if (isGenericMessage(trimmed)) {
      return getStatusFallbackMessage(status, fallback);
    }

    return trimmed;
  }

  return getStatusFallbackMessage(status, fallback);
};

/**
 * Parses a non-OK native `fetch` Response into a normalized ApiError.
 */
export const parseApiErrorResponse = async (response, endpoint = '', fallback = null) => {
  const status = typeof response?.status === 'number' ? response.status : null;
  let bodyData = null;

  try {
    if (typeof response?.text === 'function') {
      const text = await response.text();
      if (text && text.trim()) {
        bodyData = text;
      }
    }
  } catch {
    // Ignore body read failures and fall back to HTTP status message
  }

  const { rawMessage, details } = extractMessageFromData(bodyData);
  const message = sanitizeErrorMessage(rawMessage, { status, endpoint, fallback });
  const duplicateHit = rawMessage ? Boolean(mapDuplicateConstraintMessage(rawMessage, endpoint)) : false;

  let type = 'http';
  if (duplicateHit || status === 409) {
    type = 'conflict';
  } else if (details && details.length > 0) {
    type = 'validation';
  }

  return new ApiError(message, { status, type, details });
};

/**
 * Normalizes any thrown error (fetch TypeError, AbortError, Axios error, ApiError, plain Error, etc.)
 * into an ApiError with a meaningful, safe message.
 */
export const normalizeApiError = (error, { endpoint = '', fallback = null } = {}) => {
  if (error instanceof ApiError) {
    return error;
  }

  const code = error?.code || null;
  const name = error?.name || '';
  const rawMsg = typeof error?.message === 'string' ? error.message.trim() : '';

  // Timeout / abort errors (fetch AbortController & Axios ECONNABORTED)
  if (
    name === 'AbortError' ||
    name === 'TimeoutError' ||
    code === 'ECONNABORTED' ||
    code === 'ETIMEDOUT' ||
    /timed?\s*out/i.test(rawMsg)
  ) {
    return new ApiError('Request timed out. Please check your connection and try again.', {
      type: 'timeout',
      code,
      cause: error,
    });
  }

  // Network errors (fetch offline/CORS/DNS & Axios ERR_NETWORK / request with no response)
  if (
    code === 'ERR_NETWORK' ||
    (name === 'TypeError' && /failed to fetch|networkerror|load failed|network request failed/i.test(rawMsg)) ||
    /failed to fetch|network\s*error/i.test(rawMsg) ||
    (error && error.request && !error.response)
  ) {
    return new ApiError('Unable to reach the server. Please check your internet connection and try again.', {
      type: 'network',
      code,
      cause: error,
    });
  }

  // Axios-style HTTP error object: { response: { status, data }, config: { url } }
  if (error && error.response && typeof error.response === 'object') {
    const status = typeof error.response.status === 'number' ? error.response.status : null;
    const responseEndpoint = endpoint || error.config?.url || '';
    const { rawMessage, details } = extractMessageFromData(error.response.data);
    const message = sanitizeErrorMessage(rawMessage, { status, endpoint: responseEndpoint, fallback });
    const duplicateHit = rawMessage ? Boolean(mapDuplicateConstraintMessage(rawMessage, responseEndpoint)) : false;

    let type = 'http';
    if (duplicateHit || status === 409) {
      type = 'conflict';
    } else if (details && details.length > 0) {
      type = 'validation';
    }

    return new ApiError(message, { status, type, code, details, cause: error });
  }

  // Plain Error with a message
  if (rawMsg) {
    const sanitized = sanitizeErrorMessage(rawMsg, { endpoint, fallback });
    const duplicateHit = Boolean(mapDuplicateConstraintMessage(rawMsg, endpoint));
    return new ApiError(sanitized, {
      status: typeof error?.status === 'number' ? error.status : null,
      type: duplicateHit ? 'conflict' : 'unexpected',
      code,
      cause: error,
    });
  }

  // Plain backend error object passed directly
  if (error && typeof error === 'object') {
    const { rawMessage, details } = extractMessageFromData(error);
    if (rawMessage) {
      const sanitized = sanitizeErrorMessage(rawMessage, {
        status: typeof error.status === 'number' ? error.status : null,
        endpoint,
        fallback,
      });
      return new ApiError(sanitized, {
        status: typeof error.status === 'number' ? error.status : null,
        type: details && details.length > 0 ? 'validation' : 'http',
        details,
        cause: error,
      });
    }
  }

  return new ApiError(fallback || 'An unexpected error occurred. Please try again.', {
    type: 'unexpected',
    code,
    cause: error,
  });
};

/**
 * Convenience helper for UI components and toast notifications.
 */
export const getApiErrorMessage = (error, fallback = 'Something went wrong. Please try again.', options = {}) => {
  return normalizeApiError(error, { ...options, fallback }).message;
};
