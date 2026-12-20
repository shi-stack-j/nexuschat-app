import { createSlice } from '@reduxjs/toolkit';
import { isAccessJwtUnexpired } from '../../utils/jwtUtils.js';
import { AUTH_STATUS } from '../../utils/routeGuards.js';

/**
 * AUTHENTICATION & IDENTITY SLICE (authStore)
 *
 * Uses an explicit 3-state auth lifecycle:
 * - INITIALIZING: a well-formed, unexpired JWT exists in localStorage and must be verified with the backend.
 * - AUTHENTICATED: backend has verified the current JWT and populated user identity.
 * - UNAUTHENTICATED: no valid/unexpired JWT exists (or verification failed / user logged out).
 */

const readInitialAuthState = () => {
  const storedToken = localStorage.getItem('token');
  const hasValidTokenShape = isAccessJwtUnexpired(storedToken);

  if (!hasValidTokenShape) {
    if (storedToken) {
      localStorage.removeItem('token');
    }
    localStorage.removeItem('userId');
    localStorage.removeItem('nickname');
    localStorage.removeItem('avatarUrl');
    return {
      currentUserId: null,
      nickname: '',
      avatarUrl: null,
      status: 'offline',
      token: null,
      isAuthenticated: false,
      authStatus: AUTH_STATUS.UNAUTHENTICATED,
    };
  }

  return {
    currentUserId: localStorage.getItem('userId') || null,
    nickname: localStorage.getItem('nickname') || '',
    avatarUrl: localStorage.getItem('avatarUrl') || null,
    status: 'offline',
    token: storedToken,
    isAuthenticated: false,
    authStatus: AUTH_STATUS.INITIALIZING,
  };
};

const initialState = readInitialAuthState();

const authSlice = createSlice({
  name: 'auth',
  initialState,
  reducers: {
    setCurrentUser: (state, action) => {
      const { userId, nickname, nickName, avatarUrl, token } = action.payload;
      state.currentUserId = userId;
      state.nickname = nickname || nickName || userId;
      state.avatarUrl = avatarUrl || `https://api.dicebear.com/7.x/adventurer/svg?seed=${encodeURIComponent(userId)}`;
      state.token = token || state.token || null;
      state.isAuthenticated = true;
      state.authStatus = AUTH_STATUS.AUTHENTICATED;
      state.status = 'online';

      localStorage.setItem('userId', state.currentUserId);
      localStorage.setItem('nickname', state.nickname);
      localStorage.setItem('avatarUrl', state.avatarUrl);
      if (state.token) {
        localStorage.setItem('token', state.token);
      }
    },
    clearCurrentUser: (state) => {
      state.currentUserId = null;
      state.nickname = '';
      state.avatarUrl = null;
      state.status = 'offline';
      state.token = null;
      state.isAuthenticated = false;
      state.authStatus = AUTH_STATUS.UNAUTHENTICATED;

      localStorage.removeItem('userId');
      localStorage.removeItem('nickname');
      localStorage.removeItem('avatarUrl');
      localStorage.removeItem('token');
    },
    updateProfile: (state, action) => {
      const { nickname, nickName, status } = action.payload;
      if (nickname !== undefined) state.nickname = nickname;
      if (nickName !== undefined) state.nickname = nickName;
      if (status !== undefined) state.status = status;
    },
  },
});

export const { setCurrentUser, clearCurrentUser, updateProfile } = authSlice.actions;

// Selectors
export const selectCurrentUserId = (state) => state.auth.currentUserId;
export const selectCurrentUser = (state) => state.auth;
export const selectToken = (state) => state.auth.token;
export const selectIsAuthenticated = (state) => state.auth.authStatus === AUTH_STATUS.AUTHENTICATED;
export const selectAuthStatus = (state) => state.auth.authStatus;

export default authSlice.reducer;
