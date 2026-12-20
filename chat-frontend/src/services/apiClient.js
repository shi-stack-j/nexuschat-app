import { parseApiErrorResponse, normalizeApiError } from '../utils/apiError.js';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/chat-app/v1';

/**
 * Handles HTTP response validation and parses body/errors.
 */
const handleResponse = async (response, endpoint = '') => {
  if (!response.ok) {
    throw await parseApiErrorResponse(response, endpoint);
  }
  let data;
  const contentType = response.headers.get('content-type');
  if (contentType && contentType.includes('application/json')) {
    data = await response.json();
    console.log('API Response JSON:', data);
    return data;
  }
  data = await response.text();
  console.log('API Response Text:', data);
  return data;
};

/**
 * Centralized API client client.
 * Auto-injects Authorization Bearer tokens from localStorage.
 */
const apiClient = {
  request: async (endpoint, options = {}) => {
    let token = localStorage.getItem('token');
    const headers = {
      ...options.headers,
    };

    // Inject JSON content-type by default unless body is FormData or custom header overrides
    const isFormData = typeof FormData !== 'undefined' && options.body instanceof FormData;
    if (options.body && typeof options.body === 'string' && !isFormData && !headers['Content-Type']) {
      headers['Content-Type'] = 'application/json';
    }

    if (token) {
      headers['Authorization'] = `Bearer ${token}`;
    }

    const config = {
      ...options,
      headers,
    };
    console.log(`API Request: ${config.method || 'GET'} ${endpoint}`, config);
    let response;
    try {
      response = await fetch(`${API_BASE_URL}${endpoint}`, config);
    } catch (error) {
      throw normalizeApiError(error, { endpoint });
    }

    // On 401 Unauthorized, clear the expired/invalid token and auth state.
    // Password-based silent refresh has been removed; secure silent refresh requires a backend HttpOnly refresh-token endpoint.
    if (response.status === 401) {
      localStorage.removeItem('token');
      try {
        const { store } = await import('../app/store');
        const { clearCurrentUser } = await import('../features/auth/authSlice');
        store.dispatch(clearCurrentUser());
      } catch (error) {
        console.error('Failed to clear auth state after 401 response:', error);
      }
    }

    return handleResponse(response, endpoint);
  },

  get: (endpoint, options = {}) => {
    return apiClient.request(endpoint, { ...options, method: 'GET' });
  },

  post: (endpoint, body, options = {}) => {
    console.log(`POST Request to ${endpoint} with body:`, body);
    const config = {
      ...options,
      method: 'POST',
    };
    if (body !== undefined && body !== null) {
      if (typeof FormData !== 'undefined' && body instanceof FormData) {
        config.body = body;
      } else {
        config.body = JSON.stringify(body);
        if (!config.headers) {
          config.headers = {};
        }
        config.headers['Content-Type'] = 'application/json';
      }
    }
    return apiClient.request(endpoint, config);
  },

  put: (endpoint, body, options = {}) => {
    const config = {
      ...options,
      method: 'PUT',
    };
    if (body !== undefined && body !== null) {
      if (typeof FormData !== 'undefined' && body instanceof FormData) {
        config.body = body;
      } else {
        config.body = JSON.stringify(body);
        if (!config.headers) {
          config.headers = {};
        }
        config.headers['Content-Type'] = 'application/json';
      }
    }
    return apiClient.request(endpoint, config);
  },

  delete: (endpoint, options = {}) => {
    return apiClient.request(endpoint, { ...options, method: 'DELETE' });
  }
};

export default apiClient;
