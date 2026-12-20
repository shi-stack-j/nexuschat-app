import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
  ApiError,
  extractMessageFromData,
  normalizeApiError,
  parseApiErrorResponse,
  getApiErrorMessage,
} from './apiError.js';
import { shouldEmitErrorToast } from './toastHelper.js';

describe('extractMessageFromData', () => {
  it('extracts message, errorMessage, detail, and error fields', () => {
    assert.equal(extractMessageFromData({ message: 'Invalid credentials' }).rawMessage, 'Invalid credentials');
    assert.equal(extractMessageFromData({ errorMessage: 'Session expired' }).rawMessage, 'Session expired');
    assert.equal(extractMessageFromData({ detail: 'User profile is locked' }).rawMessage, 'User profile is locked');
    assert.equal(extractMessageFromData({ error: 'Custom business error' }).rawMessage, 'Custom business error');
    assert.equal(extractMessageFromData({ error: { message: 'Nested error message' } }).rawMessage, 'Nested error message');
  });

  it('prefers specific message over generic HTTP error phrase', () => {
    const result = extractMessageFromData({
      error: 'Bad Request',
      message: 'Message edit window expired',
    });
    assert.equal(result.rawMessage, 'Message edit window expired');
  });

  it('extracts validation errors from array of strings, array of objects, and map', () => {
    const fromStrings = extractMessageFromData({
      errors: ['User ID is required', 'Password is too short'],
    });
    assert.equal(fromStrings.rawMessage, 'User ID is required; Password is too short');

    const fromObjects = extractMessageFromData({
      errors: [
        { field: 'userId', defaultMessage: 'Size must be greater than 3' },
        { field: 'password', message: 'Password must contain a digit' },
      ],
    });
    assert.equal(fromObjects.rawMessage, 'Size must be greater than 3; Password must contain a digit');

    const fromMap = extractMessageFromData({
      errors: {
        userId: 'User id is must',
        password: 'Password is required',
      },
    });
    assert.equal(fromMap.rawMessage, 'User id is must; Password is required');
  });

  it('handles plain string and JSON string payloads', () => {
    assert.equal(extractMessageFromData('User not found.').rawMessage, 'User not found.');
    assert.equal(
      extractMessageFromData(JSON.stringify({ detail: 'Conversation not found or not authorized' })).rawMessage,
      'Conversation not found or not authorized'
    );
  });
});

describe('duplicate unique-constraint and internal detail sanitization', () => {
  it('maps duplicate user ID SQL errors to friendly message without leaking internals', () => {
    const err = normalizeApiError({
      response: {
        status: 500,
        data: {
          message: "could not execute statement [Duplicate entry 'alice' for key 'user_en.UKeejhwyv8cdmn99v4uo6t6qhfh']",
        },
      },
      config: { url: '/auth/register' },
    });
    assert.equal(err.message, 'This user ID is already registered.');
    assert.equal(err.type, 'conflict');
    assert.ok(!err.message.includes('user_en'));
    assert.ok(!err.message.includes('Duplicate entry'));
  });

  it('maps other table unique constraints to context-appropriate messages', () => {
    assert.equal(
      getApiErrorMessage({
        response: { status: 409, data: { message: "Duplicate entry '1-2' for key 'conversation_en.uk_conversation_user_pair'" } },
      }),
      'This conversation already exists.'
    );
    assert.equal(
      getApiErrorMessage({
        response: { status: 409, data: { message: 'Constraint violation uk_message_reaction_user' } },
      }),
      'You have already reacted to this message.'
    );
    assert.equal(
      getApiErrorMessage({
        response: { status: 409, data: { message: 'Constraint violation uk_blocker_blocked' } },
      }),
      'This user is already blocked.'
    );
    assert.equal(
      getApiErrorMessage({
        response: { status: 409, data: { message: 'Constraint violation uk_media_en_storage_key' } },
      }),
      'This media file already exists.'
    );
  });

  it('hides raw SQL, stack traces, Java exceptions, and HTML error pages', () => {
    const sqlErr = getApiErrorMessage({
      response: { status: 500, data: { message: 'SELECT * FROM messages WHERE id = 1; java.sql.SQLException: syntax error' } },
    });
    assert.equal(sqlErr, 'Something went wrong on the server. Please try again later.');

    const stackErr = getApiErrorMessage({
      response: {
        status: 500,
        data: 'org.springframework.dao.DataIntegrityViolationException\n\tat com.shiv.chat_bakend.service.AuthSer.register(AuthSer.java:69)',
      },
    });
    assert.equal(stackErr, 'Something went wrong on the server. Please try again later.');

    const htmlErr = getApiErrorMessage({
      response: { status: 502, data: '<!DOCTYPE html><html><body>502 Bad Gateway</body></html>' },
    });
    assert.equal(htmlErr, 'Something went wrong on the server. Please try again later.');
  });

  it('does not hardcode duplicate-user error for generic 500 on /auth/register', () => {
    const err = normalizeApiError({
      response: {
        status: 500,
        data: { error: 'Internal Server Error', path: '/chat-app/v1/auth/register' },
      },
      config: { url: '/auth/register' },
    });
    assert.equal(err.message, 'Something went wrong on the server. Please try again later.');
    assert.notEqual(err.message, 'This user ID is already registered.');
  });
});

describe('network, timeout, HTTP, and unexpected error classification', () => {
  it('classifies Axios and fetch network errors', () => {
    const fetchErr = normalizeApiError(new TypeError('Failed to fetch'));
    assert.equal(fetchErr.type, 'network');
    assert.match(fetchErr.message, /Unable to reach the server/i);

    const axiosErr = normalizeApiError({ code: 'ERR_NETWORK', message: 'Network Error', request: {} });
    assert.equal(axiosErr.type, 'network');
    assert.match(axiosErr.message, /Unable to reach the server/i);
  });

  it('classifies timeout and abort errors', () => {
    const abortErr = normalizeApiError(Object.assign(new Error('The operation was aborted.'), { name: 'AbortError' }));
    assert.equal(abortErr.type, 'timeout');
    assert.match(abortErr.message, /timed out/i);

    const axiosTimeout = normalizeApiError({ code: 'ECONNABORTED', message: 'timeout of 5000ms exceeded' });
    assert.equal(axiosTimeout.type, 'timeout');
    assert.match(axiosTimeout.message, /timed out/i);
  });

  it('replaces generic "Request Failed" placeholders with status-aware messages', () => {
    const err = normalizeApiError({
      response: { status: 403, data: { message: 'Request Failed' } },
    });
    assert.equal(err.message, 'You do not have permission to perform this action.');

    const uploadErr = normalizeApiError({
      response: { status: 413, data: { error: 'Payload Too Large' } },
    });
    assert.equal(uploadErr.message, 'The uploaded file is too large.');
  });

  it('preserves meaningful backend messages verbatim', () => {
    assert.equal(
      getApiErrorMessage({ response: { status: 400, data: 'Message edit window expired' } }),
      'Message edit window expired'
    );
    assert.equal(
      getApiErrorMessage({ response: { status: 400, data: { message: 'Unsupported file type: image/gif' } } }),
      'Unsupported file type: image/gif'
    );
    assert.equal(
      getApiErrorMessage({ response: { status: 400, data: 'Already loggedIn plz logout first to logIn again....' } }),
      'Already loggedIn plz logout first to logIn again....'
    );
  });

  it('handles unexpected non-Error values safely', () => {
    assert.equal(getApiErrorMessage(null, 'Custom fallback'), 'Custom fallback');
    assert.equal(getApiErrorMessage(undefined), 'Something went wrong. Please try again.');
    const existing = new ApiError('Already normalized', { status: 400 });
    assert.equal(normalizeApiError(existing), existing);
  });
});

describe('parseApiErrorResponse (fetch Response)', () => {
  it('parses JSON validation response and plain text response', async () => {
    const jsonResponse = {
      status: 400,
      text: async () => JSON.stringify({
        error: 'Bad Request',
        errors: [{ field: 'password', defaultMessage: 'Password must be between 8 and 20 characters' }],
      }),
    };
    const parsedJson = await parseApiErrorResponse(jsonResponse, '/auth/register');
    assert.equal(parsedJson.status, 400);
    assert.equal(parsedJson.type, 'validation');
    assert.equal(parsedJson.message, 'Password must be between 8 and 20 characters');

    const textResponse = {
      status: 404,
      text: async () => 'User Not found with the given id',
    };
    const parsedText = await parseApiErrorResponse(textResponse, '/user/get/unknown');
    assert.equal(parsedText.status, 404);
    assert.equal(parsedText.message, 'User Not found with the given id');

    const emptyResponse = {
      status: 401,
      text: async () => '',
    };
    const parsedEmpty = await parseApiErrorResponse(emptyResponse, '/auth/login');
    assert.equal(parsedEmpty.status, 401);
    assert.equal(parsedEmpty.message, 'Invalid credentials or your session has expired. Please sign in again.');
  });
});

describe('shouldEmitErrorToast (duplicate toast suppression)', () => {
  it('suppresses identical error messages within dedupe window and allows distinct/expired ones', () => {
    const tracker = new Map();
    assert.equal(shouldEmitErrorToast('This user ID is already registered.', 1000, tracker, 1500), true);
    assert.equal(shouldEmitErrorToast('This user ID is already registered.', 1500, tracker, 1500), false);
    assert.equal(shouldEmitErrorToast('Different error message.', 1600, tracker, 1500), true);
    assert.equal(shouldEmitErrorToast('This user ID is already registered.', 2600, tracker, 1500), true);
  });
});
