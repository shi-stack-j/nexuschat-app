import { useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { useNavigate } from 'react-router';
import { setCurrentUser } from '../features/auth/authSlice';
import { setGlobalLoading, selectGlobalLoading, selectTheme, toggleTheme } from '../features/ui/uiSlice';
import { setOnlineUsers } from '../features/chat/chatSlice';
import toastHelper from '../utils/toastHelper';
import { getApiErrorMessage } from '../utils/apiError';
import {
  normalizeEmail,
  validateUserId,
  validateFullName,
  validateEmail,
  validateIndianMobileInput,
  validatePasswordPolicy,
  validateTotpCode,
  validateRecoveryCodeInput,
} from '../utils/authValidation';
import authService from '../services/authService';
import userService from '../services/userService';
import TotpEnrollmentPanel from '../components/TotpEnrollmentPanel';
import RecoveryCodesPanel from '../components/RecoveryCodesPanel';

const EyeToggle = ({ visible, onToggle, label }) => (
  <button
    type="button"
    onClick={onToggle}
    aria-label={visible ? `Hide ${label}` : `Show ${label}`}
    className="absolute inset-y-0 right-0 pr-3 flex items-center cursor-pointer"
  >
    {visible ? (
      <svg className="w-5 h-5 text-app-muted" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M15 12a3 3 0 11-6 0 3 3 0 016 0z" />
        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M2.458 12C3.732 7.943 7.523 5 12 5c4.478 0 8.268 2.943 9.542 7-1.274 4.057-5.064 7-9.542 7-4.477 0-8.268-2.943-9.542-7z" />
      </svg>
    ) : (
      <svg className="w-5 h-5 text-app-muted" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M13.875 18.825A10.05 10.05 0 0112 19c-4.478 0-8.268-2.943-9.542-7-1.274-4.057 0-7.758 1.324-9.758M8.165 5.24a10.06 10.06 0 00-1.952 5.69M15.485 11.25a10.05 10.05 0 01-1.952 5.69M15.485 11.25c.272.85-.442 1.722-1.248 2.044M13.875 18.825c.272.85-.442 1.722-1.248 2.044M8.165 5.24c.272-.85.442-1.722 1.248-2.044" />
      </svg>
    )}
  </button>
);

export const LandingPage = ({ initialMode = 'login' }) => {
  const dispatch = useDispatch();
  const navigate = useNavigate();
  const isLoading = useSelector(selectGlobalLoading);
  const theme = useSelector(selectTheme);

  // Mode: 'login' | 'register' | 'totp-enroll' | 'recovery-codes' | 'forgot-init' | 'forgot-complete'
  const [mode, setMode] = useState(initialMode);

  // Shared auth fields (never stored in localStorage/sessionStorage except legacy login refresh)
  const [userId, setUserId] = useState('');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);

  // Pending TOTP enrollment & one-time recovery codes (in-memory React state only)
  const [enrollmentData, setEnrollmentData] = useState(null);
  const [recoveryCodes, setRecoveryCodes] = useState(null);

  // Forgot password state
  const [resetIdentifier, setResetIdentifier] = useState('');
  const [resetMessage, setResetMessage] = useState('');
  const [resetMethod, setResetMethod] = useState('totp'); // 'totp' | 'recovery'
  const [resetTotpCode, setResetTotpCode] = useState('');
  const [resetRecoveryCode, setResetRecoveryCode] = useState('');
  const [resetNewPassword, setResetNewPassword] = useState('');
  const [resetConfirmPassword, setResetConfirmPassword] = useState('');

  const clearSensitiveFields = () => {
    setPassword('');
    setConfirmPassword('');
    setResetTotpCode('');
    setResetRecoveryCode('');
    setResetNewPassword('');
    setResetConfirmPassword('');
    setShowPassword(false);
    setShowConfirmPassword(false);
  };

  const switchMode = (nextMode) => {
    clearSensitiveFields();
    setEnrollmentData(null);
    setRecoveryCodes(null);
    setResetMessage('');
    if (nextMode === 'login') {
      navigate('/login');
    } else if (nextMode === 'register') {
      navigate('/signup');
    } else if (nextMode === 'forgot-init') {
      navigate('/forgot-password');
    }
    setMode(nextMode);
  };

  const handleLoginSubmit = async (e) => {
    e.preventDefault();
    const cleanIdentifier = userId.trim();
    if (!cleanIdentifier || !password) {
      toastHelper.error('User ID (or email) and password are required.');
      return;
    }
    if (cleanIdentifier.length < 3) {
      toastHelper.error('User ID or email must be at least 3 characters.');
      return;
    }
    if (password.length < 4) {
      toastHelper.error('Password must be at least 4 characters.');
      return;
    }

    dispatch(setGlobalLoading(true));
    toastHelper.connection.connecting();
    try {
      const loginResponse = await authService.login({
        userId: cleanIdentifier,
        password,
      });
      const jwtToken = loginResponse.jwtToken;
      if (!jwtToken) {
        throw new Error('No JWT token returned from authentication server.');
      }

      localStorage.setItem('token', jwtToken);
      const profile = await userService.getCurrentUser(jwtToken);

      dispatch(
        setCurrentUser({
          userId: profile.userId,
          nickname: profile.nickName || profile.userId,
          avatarUrl: profile.avatarUrl,
          token: jwtToken,
        })
      );

      dispatch(setOnlineUsers([]));
      toastHelper.connection.connected(profile.userId);
      setPassword('');
      navigate('/chat');
    } catch (error) {
      toastHelper.connection.dismiss();
      const errMsg = getApiErrorMessage(error, 'Login failed. Please check your credentials.', { endpoint: '/auth/login' });
      if (errMsg.toLowerCase().includes('already loggedin') || errMsg.toLowerCase().includes('logout first')) {
        toastHelper.error('User is already logged in on another device or tab. Please log out from existing session first.');
      } else {
        toastHelper.error(errMsg);
      }
    } finally {
      dispatch(setGlobalLoading(false));
    }
  };

  const handleRegisterSubmit = async (e) => {
    e.preventDefault();

    const userIdErr = validateUserId(userId);
    if (userIdErr) {
      toastHelper.error(userIdErr);
      return;
    }
    const nameErr = validateFullName(fullName);
    if (nameErr) {
      toastHelper.error(nameErr);
      return;
    }
    const emailErr = validateEmail(email);
    if (emailErr) {
      toastHelper.error(emailErr);
      return;
    }
    const phoneErr = validateIndianMobileInput(phoneNumber);
    if (phoneErr) {
      toastHelper.error(phoneErr);
      return;
    }
    const passwordErr = validatePasswordPolicy(password, confirmPassword);
    if (passwordErr) {
      toastHelper.error(passwordErr);
      return;
    }

    dispatch(setGlobalLoading(true));
    try {
      const initResponse = await authService.register({
        userId: userId.trim(),
        fullName: fullName.trim(),
        nickName: fullName.trim(),
        email: normalizeEmail(email),
        phoneNumber: phoneNumber.trim(),
        password,
        confirmPassword,
        avatarUrl: null,
      });

      clearSensitiveFields();
      setEnrollmentData(initResponse);
      setMode('totp-enroll');
      toastHelper.info('Account created (pending verification). Scan the QR code to activate.');
    } catch (error) {
      toastHelper.error(getApiErrorMessage(error, 'Registration failed.', { endpoint: '/auth/register' }));
    } finally {
      dispatch(setGlobalLoading(false));
    }
  };

  const handleConfirmRegistrationTotp = async (totpCode) => {
    const res = await authService.confirmRegistrationTotp(enrollmentData.enrollmentToken, totpCode);
    setEnrollmentData(null); // Clear secret & QR immediately after enrollment
    setRecoveryCodes(res.recoveryCodes || []);
    setMode('recovery-codes');
    toastHelper.success('Account activated! Please save your recovery codes.');
  };

  const handleForgotInitSubmit = async (e) => {
    e.preventDefault();
    const identifier = resetIdentifier.trim();
    if (!identifier || identifier.length < 3) {
      toastHelper.error('Enter your registered User ID or email address.');
      return;
    }

    dispatch(setGlobalLoading(true));
    try {
      const res = await authService.initiatePasswordReset(identifier);
      setResetMessage(res.message || 'Enter your Google Authenticator code or a recovery code with your new password.');
      setMode('forgot-complete');
    } catch (error) {
      toastHelper.error(getApiErrorMessage(error, 'Could not start password reset.'));
    } finally {
      dispatch(setGlobalLoading(false));
    }
  };

  const handleForgotCompleteSubmit = async (e) => {
    e.preventDefault();
    const identifier = resetIdentifier.trim();
    if (!identifier) {
      toastHelper.error('User ID or email address is required.');
      return;
    }

    if (resetMethod === 'totp') {
      const codeErr = validateTotpCode(resetTotpCode);
      if (codeErr) {
        toastHelper.error(codeErr);
        return;
      }
    } else {
      const recErr = validateRecoveryCodeInput(resetRecoveryCode);
      if (recErr) {
        toastHelper.error(recErr);
        return;
      }
    }

    const pwErr = validatePasswordPolicy(resetNewPassword, resetConfirmPassword);
    if (pwErr) {
      toastHelper.error(pwErr);
      return;
    }

    dispatch(setGlobalLoading(true));
    try {
      const payload = {
        identifier,
        newPassword: resetNewPassword,
        confirmPassword: resetConfirmPassword,
        ...(resetMethod === 'totp'
          ? { totpCode: resetTotpCode.trim() }
          : { recoveryCode: resetRecoveryCode.trim() }),
      };
      const res = await authService.completePasswordReset(payload);
      toastHelper.success(res.message || 'Password reset successfully. Please sign in.');
      switchMode('login');
    } catch (error) {
      toastHelper.error(getApiErrorMessage(error, 'Password reset failed.'));
    } finally {
      dispatch(setGlobalLoading(false));
    }
  };

  const fieldClass = `
    w-full pl-10 pr-4 h-11 text-sm
    bg-app-bg border border-app-border
    focus:border-app-primary focus:ring-2 focus:ring-app-primary/20
    text-app-text placeholder:text-app-muted
    rounded-xl outline-none
    transition-colors duration-150
  `;

  return (
    <div className="relative w-full h-full overflow-y-auto bg-app-bg text-app-text">
      <div className="min-h-full flex flex-col px-4 py-6 sm:px-6">
        <header className="flex items-center justify-between max-w-lg mx-auto w-full">
          <div className="flex items-center gap-2.5">
            <div className="h-8 w-8 rounded-lg bg-app-primary text-white dark:text-slate-950 flex items-center justify-center">
              <svg className="w-[18px] h-[18px]" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
                <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2.2" d="M8 12h.01M12 12h.01M16 12h.01M21 12c0 4.418-4.03 8-9 8a9.863 9.863 0 01-4.255-.949L3 20l1.395-3.72C3.512 15.042 3 13.574 3 12c0-4.418 4.03-8 9-8s9 3.582 9 8z" />
              </svg>
            </div>
            <span className="text-sm font-semibold tracking-tight">NexusChat</span>
          </div>
          <button
            type="button"
            onClick={() => dispatch(toggleTheme())}
            className="h-9 w-9 rounded-xl text-app-muted hover:bg-app-surface hover:text-app-text cursor-pointer inline-flex items-center justify-center"
            aria-label={theme === 'dark' ? 'Switch to light mode' : 'Switch to dark mode'}
          >
            {theme === 'dark' ? (
              <svg className="w-5 h-5 text-amber-400" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
                <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M12 3v1m0 16v1m9-9h-1M4 12H3m15.364-6.364l-.707.707M6.343 17.657l-.707.707m0-12.728l.707.707m12.728 12.728l.707.707M12 8a4 4 0 100 8 4 4 0 000-8z" />
              </svg>
            ) : (
              <svg className="w-5 h-5" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
                <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M20.354 15.354A9 9 0 018.646 3.646 9.003 9.003 0 0012 21a9.003 9.003 0 008.354-5.646z" />
              </svg>
            )}
          </button>
        </header>

        <main className="flex-1 flex items-center justify-center py-8">
          <div className="w-full max-w-md bg-app-surface border border-app-border rounded-2xl p-6 sm:p-8 shadow-sm">
            {mode === 'totp-enroll' && enrollmentData ? (
              <TotpEnrollmentPanel
                qrCodeDataUri={enrollmentData.qrCodeDataUri}
                manualSetupKey={enrollmentData.manualSetupKey}
                accountLabel={enrollmentData.accountLabel}
                issuer={enrollmentData.issuer}
                onVerify={handleConfirmRegistrationTotp}
                onCancel={() => switchMode('login')}
              />
            ) : mode === 'recovery-codes' && recoveryCodes ? (
              <RecoveryCodesPanel
                recoveryCodes={recoveryCodes}
                doneLabel="Continue to Sign In"
                onDone={() => switchMode('login')}
              />
            ) : mode === 'forgot-init' ? (
              <form onSubmit={handleForgotInitSubmit} className="space-y-4">
                <div className="mb-2">
                  <h1 className="text-xl font-semibold tracking-tight text-app-text">Reset your password</h1>
                  <p className="text-sm text-app-muted mt-1.5 leading-relaxed">
                    Enter your registered User ID or email. You will verify ownership using Google Authenticator or a one-time recovery code.
                  </p>
                </div>
                <div>
                  <label htmlFor="reset-identifier" className="block text-xs font-semibold text-app-muted mb-1.5">
                    User ID or Email
                  </label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-app-muted">
                      <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M16 7a4 4 0 11-8 0 4 4 0 018 0zM12 14a7 7 0 00-7 7h14a7 7 0 00-7-7z" />
                      </svg>
                    </span>
                    <input
                      id="reset-identifier"
                      type="text"
                      value={resetIdentifier}
                      onChange={(e) => setResetIdentifier(e.target.value)}
                      placeholder="your_user_id or email@example.com"
                      required
                      className={fieldClass}
                    />
                  </div>
                </div>
                <button
                  type="submit"
                  disabled={isLoading}
                  className="w-full h-11 rounded-xl font-semibold text-sm cursor-pointer bg-app-primary hover:bg-app-primary-hover text-white dark:text-slate-950 disabled:opacity-60"
                >
                  {isLoading ? 'Checking…' : 'Continue'}
                </button>
                <div className="text-center pt-1">
                  <button type="button" onClick={() => switchMode('login')} className="text-sm text-app-primary hover:underline font-medium cursor-pointer">
                    Back to Sign in
                  </button>
                </div>
              </form>
            ) : mode === 'forgot-complete' ? (
              <form onSubmit={handleForgotCompleteSubmit} className="space-y-4">
                <div>
                  <h1 className="text-xl font-semibold tracking-tight text-app-text">Verify & set new password</h1>
                  {resetMessage && (
                    <p className="text-xs text-app-muted mt-1.5 leading-relaxed">{resetMessage}</p>
                  )}
                </div>

                <div className="grid grid-cols-2 gap-2">
                  <button
                    type="button"
                    onClick={() => setResetMethod('totp')}
                    className={`h-9 rounded-xl text-xs font-semibold border cursor-pointer ${
                      resetMethod === 'totp'
                        ? 'bg-app-primary/15 border-app-primary text-app-primary'
                        : 'bg-app-bg border-app-border text-app-muted'
                    }`}
                  >
                    Authenticator code
                  </button>
                  <button
                    type="button"
                    onClick={() => setResetMethod('recovery')}
                    className={`h-9 rounded-xl text-xs font-semibold border cursor-pointer ${
                      resetMethod === 'recovery'
                        ? 'bg-app-primary/15 border-app-primary text-app-primary'
                        : 'bg-app-bg border-app-border text-app-muted'
                    }`}
                  >
                    Recovery code
                  </button>
                </div>

                {resetMethod === 'totp' ? (
                  <div>
                    <label htmlFor="reset-totp" className="block text-xs font-semibold text-app-muted mb-1.5">
                      6-digit Google Authenticator code
                    </label>
                    <input
                      id="reset-totp"
                      type="text"
                      inputMode="numeric"
                      maxLength={6}
                      value={resetTotpCode}
                      onChange={(e) => setResetTotpCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
                      placeholder="000000"
                      required
                      className="w-full h-11 px-4 text-center font-mono tracking-[0.35em] bg-app-bg border border-app-border rounded-xl outline-none text-app-text focus:border-app-primary"
                    />
                  </div>
                ) : (
                  <div>
                    <label htmlFor="reset-recovery" className="block text-xs font-semibold text-app-muted mb-1.5">
                      One-time recovery code
                    </label>
                    <input
                      id="reset-recovery"
                      type="text"
                      value={resetRecoveryCode}
                      onChange={(e) => setResetRecoveryCode(e.target.value.toUpperCase())}
                      placeholder="XXXX-XXXX-XXXX"
                      required
                      className="w-full h-11 px-4 text-center font-mono tracking-wider bg-app-bg border border-app-border rounded-xl outline-none text-app-text focus:border-app-primary"
                    />
                  </div>
                )}

                <div>
                  <label htmlFor="reset-new-pw" className="block text-xs font-semibold text-app-muted mb-1.5">
                    New Password (4+ characters)
                  </label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-app-muted">
                      <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M12 15v2m-6 4h12a2 2 0 002-2v-6a2 2 0 00-2-2H6a2 2 0 00-2 2v6a2 2 0 002 2zm10-10V7a4 4 0 00-8 0v4h8z" />
                      </svg>
                    </span>
                    <input
                      id="reset-new-pw"
                      type={showPassword ? 'text' : 'password'}
                      autoComplete="new-password"
                      minLength={4}
                      value={resetNewPassword}
                      onChange={(e) => setResetNewPassword(e.target.value)}
                      placeholder="••••"
                      required
                      className={`${fieldClass} pr-12`}
                    />
                    <EyeToggle visible={showPassword} onToggle={() => setShowPassword((v) => !v)} label="new password" />
                  </div>
                </div>

                <div>
                  <label htmlFor="reset-confirm-pw" className="block text-xs font-semibold text-app-muted mb-1.5">
                    Confirm New Password
                  </label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-app-muted">
                      <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M12 15v2m-6 4h12a2 2 0 002-2v-6a2 2 0 00-2-2H6a2 2 0 00-2 2v6a2 2 0 002 2zm10-10V7a4 4 0 00-8 0v4h8z" />
                      </svg>
                    </span>
                    <input
                      id="reset-confirm-pw"
                      type={showConfirmPassword ? 'text' : 'password'}
                      autoComplete="new-password"
                      minLength={4}
                      value={resetConfirmPassword}
                      onChange={(e) => setResetConfirmPassword(e.target.value)}
                      placeholder="••••"
                      required
                      className={`${fieldClass} pr-12`}
                    />
                    <EyeToggle visible={showConfirmPassword} onToggle={() => setShowConfirmPassword((v) => !v)} label="confirm password" />
                  </div>
                </div>

                <button
                  type="submit"
                  disabled={isLoading}
                  className="w-full h-11 rounded-xl font-semibold text-sm cursor-pointer bg-app-primary hover:bg-app-primary-hover text-white dark:text-slate-950 disabled:opacity-60"
                >
                  {isLoading ? 'Resetting…' : 'Reset Password'}
                </button>
                <div className="text-center pt-1">
                  <button type="button" onClick={() => switchMode('login')} className="text-sm text-app-primary hover:underline font-medium cursor-pointer">
                    Back to Sign in
                  </button>
                </div>
              </form>
            ) : mode === 'register' ? (
              <form onSubmit={handleRegisterSubmit} className="space-y-3.5">
                <div className="mb-3">
                  <h1 className="text-xl font-semibold tracking-tight text-app-text">Create your account</h1>
                  <p className="text-sm text-app-muted mt-1 leading-relaxed">
                    You will set up Google Authenticator in the next step to activate your account.
                  </p>
                </div>

                <div>
                  <label htmlFor="full-name" className="block text-xs font-semibold text-app-muted mb-1">Full Name</label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-app-muted">
                      <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M5.121 17.804A13.937 13.937 0 0112 16c2.5 0 4.847.655 6.879 1.804M15 10a3 3 0 11-6 0 3 3 0 016 0z" />
                      </svg>
                    </span>
                    <input
                      id="full-name"
                      type="text"
                      value={fullName}
                      onChange={(e) => setFullName(e.target.value)}
                      placeholder="Your full name"
                      required
                      className={fieldClass}
                    />
                  </div>
                </div>

                <div>
                  <label htmlFor="reg-user-id" className="block text-xs font-semibold text-app-muted mb-1">User ID</label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-app-muted">
                      <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M16 7a4 4 0 11-8 0 4 4 0 018 0zM12 14a7 7 0 00-7 7h14a7 7 0 00-7-7z" />
                      </svg>
                    </span>
                    <input
                      id="reg-user-id"
                      type="text"
                      autoComplete="username"
                      value={userId}
                      onChange={(e) => setUserId(e.target.value)}
                      placeholder="4-20 chars (letters, numbers, _)"
                      required
                      className={fieldClass}
                    />
                  </div>
                </div>

                <div>
                  <label htmlFor="reg-email" className="block text-xs font-semibold text-app-muted mb-1">Email Address</label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-app-muted">
                      <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M3 8l7.89 5.26a2 2 0 002.22 0L21 8M5 19h14a2 2 0 002-2V7a2 2 0 00-2-2H5a2 2 0 00-2 2v10a2 2 0 002 2z" />
                      </svg>
                    </span>
                    <input
                      id="reg-email"
                      type="email"
                      autoComplete="email"
                      value={email}
                      onChange={(e) => setEmail(e.target.value)}
                      placeholder="you@example.com"
                      required
                      className={fieldClass}
                    />
                  </div>
                </div>

                <div>
                  <label htmlFor="reg-phone" className="block text-xs font-semibold text-app-muted mb-1">
                    Mobile Number (India +91)
                  </label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-app-muted">
                      <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M3 5a2 2 0 012-2h3.28a1 1 0 01.948.684l1.498 4.493a1 1 0 01-.502 1.21l-2.257 1.13a11.042 11.042 0 005.516 5.516l1.13-2.257a1 1 0 011.21-.502l4.493 1.498a1 1 0 01.684.949V19a2 2 0 01-2 2h-1C9.716 21 3 14.284 3 6V5z" />
                      </svg>
                    </span>
                    <input
                      id="reg-phone"
                      type="tel"
                      autoComplete="tel"
                      value={phoneNumber}
                      onChange={(e) => setPhoneNumber(e.target.value)}
                      placeholder="9876543210 or +919876543210"
                      required
                      className={fieldClass}
                    />
                  </div>
                  <p className="text-[11px] text-app-muted mt-1">
                    Email and phone ownership are not verified yet.
                  </p>
                </div>

                <div>
                  <label htmlFor="reg-password" className="block text-xs font-semibold text-app-muted mb-1">
                    Password (4+ chars, upper/lower/digit/symbol)
                  </label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-app-muted">
                      <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M12 15v2m-6 4h12a2 2 0 002-2v-6a2 2 0 00-2-2H6a2 2 0 00-2 2v6a2 2 0 002 2zm10-10V7a4 4 0 00-8 0v4h8z" />
                      </svg>
                    </span>
                    <input
                      id="reg-password"
                      type={showPassword ? 'text' : 'password'}
                      autoComplete="new-password"
                      minLength={4}
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      placeholder="••••"
                      required
                      className={`${fieldClass} pr-12`}
                    />
                    <EyeToggle visible={showPassword} onToggle={() => setShowPassword((v) => !v)} label="password" />
                  </div>
                </div>

                <div>
                  <label htmlFor="reg-confirm-password" className="block text-xs font-semibold text-app-muted mb-1">
                    Confirm Password
                  </label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-app-muted">
                      <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M12 15v2m-6 4h12a2 2 0 002-2v-6a2 2 0 00-2-2H6a2 2 0 00-2 2v6a2 2 0 002 2zm10-10V7a4 4 0 00-8 0v4h8z" />
                      </svg>
                    </span>
                    <input
                      id="reg-confirm-password"
                      type={showConfirmPassword ? 'text' : 'password'}
                      autoComplete="new-password"
                      minLength={4}
                      value={confirmPassword}
                      onChange={(e) => setConfirmPassword(e.target.value)}
                      placeholder="••••"
                      required
                      className={`${fieldClass} pr-12`}
                    />
                    <EyeToggle visible={showConfirmPassword} onToggle={() => setShowConfirmPassword((v) => !v)} label="confirm password" />
                  </div>
                </div>

                <button
                  type="submit"
                  disabled={isLoading}
                  className="w-full h-11 rounded-xl font-semibold text-sm cursor-pointer mt-2 bg-app-primary hover:bg-app-primary-hover text-white dark:text-slate-950 disabled:opacity-60 transition-colors duration-150"
                >
                  {isLoading ? 'Creating account…' : 'Continue to Authenticator Setup'}
                </button>

                <div className="text-center pt-1">
                  <button
                    type="button"
                    onClick={() => switchMode('login')}
                    className="text-sm text-app-primary hover:underline font-medium cursor-pointer"
                  >
                    Already have an account? Sign in
                  </button>
                </div>
              </form>
            ) : (
              <form onSubmit={handleLoginSubmit} className="space-y-4">
                <div className="mb-6">
                  <h1 className="text-xl font-semibold tracking-tight text-app-text">Sign in</h1>
                  <p className="text-sm text-app-muted mt-1.5 leading-relaxed">
                    Enter your credentials to open your conversations.
                  </p>
                </div>

                <div>
                  <label htmlFor="user-id" className="block text-xs font-semibold text-app-muted mb-1.5">
                    User ID or Email
                  </label>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-app-muted">
                      <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M16 7a4 4 0 11-8 0 4 4 0 018 0zM12 14a7 7 0 00-7 7h14a7 7 0 00-7-7z" />
                      </svg>
                    </span>
                    <input
                      id="user-id"
                      type="text"
                      autoComplete="username"
                      value={userId}
                      onChange={(e) => setUserId(e.target.value)}
                      placeholder="your_user_id or email@example.com"
                      required
                      className={fieldClass}
                    />
                  </div>
                </div>

                <div>
                  <div className="flex items-center justify-between mb-1.5">
                    <label htmlFor="password" className="block text-xs font-semibold text-app-muted">
                      Password
                    </label>
                    <button
                      type="button"
                      onClick={() => {
                        setResetIdentifier(userId.trim());
                        switchMode('forgot-init');
                      }}
                      className="text-xs text-app-primary hover:underline cursor-pointer"
                    >
                      Forgot password?
                    </button>
                  </div>
                  <div className="relative">
                    <span className="absolute inset-y-0 left-0 pl-3.5 flex items-center pointer-events-none text-app-muted">
                      <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M12 15v2m-6 4h12a2 2 0 002-2v-6a2 2 0 00-2-2H6a2 2 0 00-2 2v6a2 2 0 002 2zm10-10V7a4 4 0 00-8 0v4h8z" />
                      </svg>
                    </span>
                    <input
                      id="password"
                      type={showPassword ? 'text' : 'password'}
                      autoComplete="current-password"
                      minLength={4}
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      placeholder="••••"
                      required
                      className={`${fieldClass} pr-12`}
                    />
                    <EyeToggle visible={showPassword} onToggle={() => setShowPassword((v) => !v)} label="password" />
                  </div>
                </div>

                <button
                  type="submit"
                  disabled={isLoading}
                  className="
                    w-full h-11 rounded-xl font-semibold text-sm cursor-pointer mt-2
                    bg-app-primary hover:bg-app-primary-hover
                    text-white dark:text-slate-950
                    disabled:opacity-60 disabled:cursor-not-allowed
                    transition-colors duration-150
                    focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-app-primary
                  "
                >
                  {isLoading ? 'Signing in…' : 'Sign in'}
                </button>

                <div className="text-center pt-1">
                  <button
                    type="button"
                    onClick={() => switchMode('register')}
                    className="text-sm text-app-primary hover:underline font-medium cursor-pointer"
                  >
                    Don&apos;t have an account? Create one
                  </button>
                </div>
              </form>
            )}
          </div>
        </main>
      </div>
    </div>
  );
};

export default LandingPage;
