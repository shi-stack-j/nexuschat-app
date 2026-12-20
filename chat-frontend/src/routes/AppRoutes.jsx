import { useEffect } from 'react';
import { Routes, Route, Navigate, useLocation } from 'react-router';
import { useDispatch, useSelector } from 'react-redux';
import {
  clearCurrentUser,
  selectAuthStatus,
  selectToken,
  setCurrentUser,
} from '../features/auth/authSlice';
import { selectGlobalLoading, selectTheme } from '../features/ui/uiSlice';
import {
  AUTH_STATUS,
  getSafeRedirectPath,
  resolveGuestRouteAction,
  resolveProtectedRouteAction,
} from '../utils/routeGuards';
import { isAccessJwtUnexpired } from '../utils/jwtUtils';
import userService from '../services/userService';

// Import Pages
import LandingPage from '../pages/LandingPage';
import ChatPage from '../pages/ChatPage';
import NotFoundPage from '../pages/NotFoundPage';
import Loader from '../components/Loader';

const ProtectedRoute = ({ children }) => {
  const authStatus = useSelector(selectAuthStatus);
  const location = useLocation();
  const action = resolveProtectedRouteAction(authStatus);

  if (action === 'WAIT') {
    return <Loader />;
  }
  if (action === 'REDIRECT_LOGIN') {
    return <Navigate to="/login" replace state={{ from: `${location.pathname}${location.search}` }} />;
  }
  return children;
};

const GuestRoute = ({ children }) => {
  const authStatus = useSelector(selectAuthStatus);
  const location = useLocation();
  const action = resolveGuestRouteAction(authStatus);

  if (action === 'WAIT') {
    return <Loader />;
  }
  if (action === 'REDIRECT_APP') {
    const target = getSafeRedirectPath(location.state?.from, '/chat');
    return <Navigate to={target} replace />;
  }
  return children;
};

/**
 * ROUTING CONFIGURATION
 *
 * Guest-only routes (redirect authenticated users to /chat):
 * - `/`, `/login` : Sign in
 * - `/signup`, `/register` : Registration & Google Authenticator enrollment
 * - `/forgot-password` : Self-service TOTP / recovery-code password reset
 *
 * Authenticated routes (redirect unauthenticated/invalid/expired users to /login):
 * - `/chat` : Main NexusChat workspace
 *
 * Fallback route:
 * - `*` : 404 NotFoundPage
 */
export const AppRoutes = () => {
  const dispatch = useDispatch();
  const authStatus = useSelector(selectAuthStatus);
  const token = useSelector(selectToken);
  const isGlobalLoading = useSelector(selectGlobalLoading);
  const theme = useSelector(selectTheme);

  useEffect(() => {
    if (theme === 'dark') {
      document.documentElement.classList.add('dark');
    } else {
      document.documentElement.classList.remove('dark');
    }
  }, [theme]);

  // Verify any stored unexpired JWT against the backend before resolving route guards
  useEffect(() => {
    if (authStatus !== AUTH_STATUS.INITIALIZING) {
      return undefined;
    }

    let active = true;
    if (!isAccessJwtUnexpired(token)) {
      dispatch(clearCurrentUser());
      return undefined;
    }

    userService
      .getCurrentUser(token)
      .then((profile) => {
        if (!active) return;
        if (!profile || !profile.userId) {
          dispatch(clearCurrentUser());
          return;
        }
        dispatch(
          setCurrentUser({
            userId: profile.userId,
            nickname: profile.nickName || profile.userId,
            avatarUrl: profile.avatarUrl,
            token,
          })
        );
      })
      .catch(() => {
        if (!active) return;
        dispatch(clearCurrentUser());
      });

    return () => {
      active = false;
    };
  }, [authStatus, token, dispatch]);

  return (
    <div className="h-full">
      {isGlobalLoading && <Loader />}

      <Routes>
        {/* Guest-only auth routes */}
        <Route
          path="/"
          element={
            <GuestRoute>
              <LandingPage key="root-login" initialMode="login" />
            </GuestRoute>
          }
        />
        <Route
          path="/login"
          element={
            <GuestRoute>
              <LandingPage key="login" initialMode="login" />
            </GuestRoute>
          }
        />
        <Route
          path="/signup"
          element={
            <GuestRoute>
              <LandingPage key="signup" initialMode="register" />
            </GuestRoute>
          }
        />
        <Route
          path="/register"
          element={
            <GuestRoute>
              <LandingPage key="register" initialMode="register" />
            </GuestRoute>
          }
        />
        <Route
          path="/forgot-password"
          element={
            <GuestRoute>
              <LandingPage key="forgot-password" initialMode="forgot-init" />
            </GuestRoute>
          }
        />

        {/* Authenticated workspace */}
        <Route
          path="/chat"
          element={
            <ProtectedRoute>
              <ChatPage />
            </ProtectedRoute>
          }
        />

        {/* Fallback route */}
        <Route path="*" element={<NotFoundPage />} />
      </Routes>
    </div>
  );
};

export default AppRoutes;
