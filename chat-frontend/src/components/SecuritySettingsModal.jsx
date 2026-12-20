import { useEffect, useState, useCallback } from 'react';
import { useDispatch } from 'react-redux';
import { useNavigate } from 'react-router';
import accountSecurityService from '../services/accountSecurityService';
import chatService from '../services/chatService';
import { clearCurrentUser } from '../features/auth/authSlice';
import { clearSelectedChat, resetChatState, setSearchQuery } from '../features/chat/chatSlice';
import TotpEnrollmentPanel from './TotpEnrollmentPanel';
import RecoveryCodesPanel from './RecoveryCodesPanel';
import toastHelper from '../utils/toastHelper';
import { getApiErrorMessage } from '../utils/apiError';
import { validatePasswordPolicy, validateTotpCode } from '../utils/authValidation';

const PasswordInput = ({ id, label, value, onChange, placeholder, autoComplete, minLength }) => {
  const [visible, setVisible] = useState(false);
  return (
    <div>
      <label htmlFor={id} className="block text-xs font-semibold text-app-muted mb-1">
        {label}
      </label>
      <div className="relative">
        <input
          id={id}
          type={visible ? 'text' : 'password'}
          autoComplete={autoComplete}
          minLength={minLength}
          value={value}
          onChange={onChange}
          placeholder={placeholder}
          required
          className="w-full h-10 pl-3 pr-10 text-sm bg-app-bg border border-app-border rounded-xl outline-none text-app-text focus:border-app-primary focus:ring-2 focus:ring-app-primary/20"
        />
        <button
          type="button"
          onClick={() => setVisible((v) => !v)}
          aria-label={visible ? `Hide ${label.toLowerCase()}` : `Show ${label.toLowerCase()}`}
          className="absolute inset-y-0 right-0 pr-3 flex items-center text-app-muted hover:text-app-text cursor-pointer"
        >
          {visible ? (
            <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
              <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M15 12a3 3 0 11-6 0 3 3 0 016 0z" />
              <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M2.458 12C3.732 7.943 7.523 5 12 5c4.478 0 8.268 2.943 9.542 7-1.274 4.057-5.064 7-9.542 7-4.477 0-8.268-2.943-9.542-7z" />
            </svg>
          ) : (
            <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
              <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M13.875 18.825A10.05 10.05 0 0112 19c-4.478 0-8.268-2.943-9.542-7-1.274-4.057 0-7.758 1.324-9.758M8.165 5.24a10.06 10.06 0 00-1.952 5.69M15.485 11.25a10.05 10.05 0 01-1.952 5.69M15.485 11.25c.272.85-.442 1.722-1.248 2.044M13.875 18.825c.272.85-.442 1.722-1.248 2.044M8.165 5.24c.272-.85.442-1.722 1.248-2.044" />
            </svg>
          )}
        </button>
      </div>
    </div>
  );
};

export const SecuritySettingsModal = ({ open, onClose }) => {
  if (!open) return null;
  return <SecuritySettingsModalContent onClose={onClose} />;
};

const SecuritySettingsModalContent = ({ onClose }) => {
  const dispatch = useDispatch();
  const navigate = useNavigate();

  const [status, setStatus] = useState(null);
  const [loading, setLoading] = useState(true);
  const [activeTab, setActiveTab] = useState('overview'); // overview | enroll | password | recovery
  const [enrollmentSetup, setEnrollmentSetup] = useState(null);
  const [oneTimeCodes, setOneTimeCodes] = useState(null);

  // Password change state (never stored in web storage)
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [passwordTotpCode, setPasswordTotpCode] = useState('');
  const [regenTotpCode, setRegenTotpCode] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const loadStatus = useCallback(async () => {
    setLoading(true);
    try {
      const data = await accountSecurityService.getStatus();
      setStatus(data);
    } catch (error) {
      toastHelper.error(getApiErrorMessage(error, 'Failed to load account security status.'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    let active = true;
    accountSecurityService.getStatus()
      .then((data) => {
        if (active) setStatus(data);
      })
      .catch((error) => {
        if (active) toastHelper.error(getApiErrorMessage(error, 'Failed to load account security status.'));
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => { active = false; };
  }, []);

  const handleStartEnrollment = async () => {
    setSubmitting(true);
    try {
      const data = await accountSecurityService.startTotpEnrollment();
      setEnrollmentSetup(data);
      setActiveTab('enroll');
    } catch (error) {
      toastHelper.error(getApiErrorMessage(error, 'Failed to start Google Authenticator setup.'));
    } finally {
      setSubmitting(false);
    }
  };

  const handleConfirmEnrollment = async (code) => {
    const res = await accountSecurityService.confirmTotpEnrollment(code);
    setEnrollmentSetup(null); // Drop secret immediately after confirmation
    setOneTimeCodes(res.recoveryCodes || []);
    setActiveTab('recovery-display');
    toastHelper.success('Google Authenticator enabled successfully.');
    await loadStatus();
  };

  const handleChangePassword = async (e) => {
    e.preventDefault();
    if (!currentPassword) {
      toastHelper.error('Current password is required.');
      return;
    }
    const pwErr = validatePasswordPolicy(newPassword, confirmPassword);
    if (pwErr) {
      toastHelper.error(pwErr);
      return;
    }
    if (currentPassword === newPassword) {
      toastHelper.error('New password must be different from your current password.');
      return;
    }
    const totpErr = validateTotpCode(passwordTotpCode);
    if (totpErr) {
      toastHelper.error(totpErr);
      return;
    }

    setSubmitting(true);
    try {
      const res = await accountSecurityService.changePassword({
        currentPassword,
        newPassword,
        confirmPassword,
        totpCode: passwordTotpCode.trim(),
      });
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      setPasswordTotpCode('');
      toastHelper.success(res.message || 'Password changed. Please sign in again.');

      // Force re-authentication since server invalidated prior JWTs
      chatService.disconnect();
      localStorage.removeItem('token');
      localStorage.removeItem('userId');
      dispatch(clearCurrentUser());
      dispatch(clearSelectedChat());
      dispatch(setSearchQuery(''));
      dispatch(resetChatState());
      onClose();
      navigate('/');
    } catch (error) {
      toastHelper.error(getApiErrorMessage(error, 'Failed to change password.'));
    } finally {
      setSubmitting(false);
    }
  };

  const handleRegenerateCodes = async (e) => {
    e.preventDefault();
    const totpErr = validateTotpCode(regenTotpCode);
    if (totpErr) {
      toastHelper.error(totpErr);
      return;
    }

    setSubmitting(true);
    try {
      const res = await accountSecurityService.regenerateRecoveryCodes(regenTotpCode.trim());
      setRegenTotpCode('');
      setOneTimeCodes(res.recoveryCodes || []);
      setActiveTab('recovery-display');
      toastHelper.success('New recovery codes generated.');
      await loadStatus();
    } catch (error) {
      toastHelper.error(getApiErrorMessage(error, 'Failed to regenerate recovery codes.'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4"
      role="dialog"
      aria-modal="true"
      aria-label="Account Security"
    >
      <div className="w-full max-w-md max-h-[90vh] overflow-y-auto bg-app-surface border border-app-border rounded-2xl shadow-xl p-5 sm:p-6 space-y-4">
        <div className="flex items-center justify-between gap-2 pb-2 border-b border-app-border">
          <h2 className="text-base font-semibold text-app-text">Account Security</h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close security settings"
            className="h-8 w-8 rounded-lg text-app-muted hover:text-app-text hover:bg-app-bg inline-flex items-center justify-center cursor-pointer"
          >
            <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24" aria-hidden="true">
              <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M6 18L18 6M6 6l12 12" />
            </svg>
          </button>
        </div>

        {loading && !status ? (
          <p className="text-sm text-app-muted py-6 text-center">Loading security status…</p>
        ) : activeTab === 'recovery-display' && oneTimeCodes ? (
          <RecoveryCodesPanel
            recoveryCodes={oneTimeCodes}
            doneLabel="Done"
            onDone={() => {
              setOneTimeCodes(null);
              setActiveTab('overview');
            }}
          />
        ) : activeTab === 'enroll' && enrollmentSetup ? (
          <TotpEnrollmentPanel
            qrCodeDataUri={enrollmentSetup.qrCodeDataUri}
            manualSetupKey={enrollmentSetup.manualSetupKey}
            accountLabel={enrollmentSetup.accountLabel}
            issuer={enrollmentSetup.issuer}
            submitLabel="Verify & Enable Authenticator"
            onVerify={handleConfirmEnrollment}
            onCancel={() => {
              setEnrollmentSetup(null);
              setActiveTab('overview');
            }}
          />
        ) : activeTab === 'password' ? (
          <form onSubmit={handleChangePassword} className="space-y-3">
            <p className="text-xs text-app-muted">
              Changing your password requires a fresh 6-digit Google Authenticator code and will sign out existing sessions.
            </p>
            <PasswordInput
              id="sec-current-pw"
              label="Current password"
              value={currentPassword}
              onChange={(e) => setCurrentPassword(e.target.value)}
              placeholder="Current password"
              autoComplete="current-password"
            />
            <PasswordInput
              id="sec-new-pw"
              label="New password (4+ characters)"
              minLength={4}
              value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)}
              placeholder="New strong password"
              autoComplete="new-password"
            />
            <PasswordInput
              id="sec-confirm-pw"
              label="Confirm new password"
              minLength={4}
              value={confirmPassword}
              onChange={(e) => setConfirmPassword(e.target.value)}
              placeholder="Confirm new password"
              autoComplete="new-password"
            />
            <div>
              <label htmlFor="sec-pw-totp" className="block text-xs font-semibold text-app-muted mb-1">
                Google Authenticator code
              </label>
              <input
                id="sec-pw-totp"
                type="text"
                inputMode="numeric"
                maxLength={6}
                value={passwordTotpCode}
                onChange={(e) => setPasswordTotpCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
                placeholder="000000"
                required
                className="w-full h-10 px-3 text-center font-mono tracking-[0.3em] bg-app-bg border border-app-border rounded-xl outline-none text-app-text focus:border-app-primary"
              />
            </div>
            <div className="flex gap-2 pt-1">
              <button
                type="button"
                onClick={() => setActiveTab('overview')}
                className="flex-1 h-10 rounded-xl border border-app-border text-xs font-medium text-app-text cursor-pointer"
              >
                Back
              </button>
              <button
                type="submit"
                disabled={submitting}
                className="flex-1 h-10 rounded-xl bg-app-primary hover:bg-app-primary-hover text-white dark:text-slate-950 text-xs font-semibold cursor-pointer disabled:opacity-60"
              >
                {submitting ? 'Updating…' : 'Update password'}
              </button>
            </div>
          </form>
        ) : activeTab === 'recovery' ? (
          <form onSubmit={handleRegenerateCodes} className="space-y-3">
            <p className="text-xs text-app-muted leading-relaxed">
              Generating new recovery codes will <span className="font-semibold text-app-text">invalidate all previously generated codes</span>.
              Enter a fresh 6-digit code from Google Authenticator to continue.
            </p>
            <div>
              <label htmlFor="sec-regen-totp" className="block text-xs font-semibold text-app-muted mb-1">
                Google Authenticator code
              </label>
              <input
                id="sec-regen-totp"
                type="text"
                inputMode="numeric"
                maxLength={6}
                value={regenTotpCode}
                onChange={(e) => setRegenTotpCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
                placeholder="000000"
                required
                className="w-full h-10 px-3 text-center font-mono tracking-[0.3em] bg-app-bg border border-app-border rounded-xl outline-none text-app-text focus:border-app-primary"
              />
            </div>
            <div className="flex gap-2 pt-1">
              <button
                type="button"
                onClick={() => setActiveTab('overview')}
                className="flex-1 h-10 rounded-xl border border-app-border text-xs font-medium text-app-text cursor-pointer"
              >
                Back
              </button>
              <button
                type="submit"
                disabled={submitting}
                className="flex-1 h-10 rounded-xl bg-app-primary hover:bg-app-primary-hover text-white dark:text-slate-950 text-xs font-semibold cursor-pointer disabled:opacity-60"
              >
                {submitting ? 'Generating…' : 'Regenerate codes'}
              </button>
            </div>
          </form>
        ) : status ? (
          <div className="space-y-4">
            <div className="space-y-2 text-xs bg-app-bg border border-app-border rounded-xl p-3.5">
              <div className="flex justify-between gap-2">
                <span className="text-app-muted">User ID</span>
                <span className="font-medium text-app-text">{status.userId}</span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-app-muted">Email</span>
                <span className="font-medium text-app-text truncate">
                  {status.email || 'Not set'}
                  {status.email && <span className="ml-1.5 text-[10px] text-amber-500">(unverified)</span>}
                </span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-app-muted">Mobile</span>
                <span className="font-medium text-app-text">
                  {status.phoneNumber || 'Not set'}
                  {status.phoneNumber && (
                    <span className="ml-1.5 text-[10px] text-amber-500">
                      ({status.phoneVerified ? 'verified' : 'unverified'})
                    </span>
                  )}
                </span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-app-muted">Google Authenticator</span>
                <span className={`font-semibold ${status.totpEnabled ? 'text-emerald-500' : 'text-amber-500'}`}>
                  {status.totpEnabled ? 'Enabled' : 'Not enrolled'}
                </span>
              </div>
              {status.totpEnabled && (
                <div className="flex justify-between gap-2">
                  <span className="text-app-muted">Unused recovery codes</span>
                  <span className="font-medium text-app-text">{status.remainingRecoveryCodes}</span>
                </div>
              )}
            </div>

            {!status.totpEnabled ? (
              <div className="space-y-2">
                <p className="text-xs text-amber-600 dark:text-amber-400 bg-amber-500/10 border border-amber-500/20 rounded-xl p-3">
                  Enroll Google Authenticator to unlock password changes, self-service password reset, and recovery codes.
                </p>
                <button
                  type="button"
                  disabled={submitting}
                  onClick={handleStartEnrollment}
                  className="w-full h-10 rounded-xl bg-app-primary hover:bg-app-primary-hover text-white dark:text-slate-950 text-xs font-semibold cursor-pointer disabled:opacity-60"
                >
                  {submitting ? 'Preparing QR code…' : 'Set up Google Authenticator'}
                </button>
              </div>
            ) : (
              <div className="space-y-2">
                <button
                  type="button"
                  onClick={() => setActiveTab('password')}
                  className="w-full h-10 rounded-xl bg-app-primary hover:bg-app-primary-hover text-white dark:text-slate-950 text-xs font-semibold cursor-pointer"
                >
                  Change Password
                </button>
                <button
                  type="button"
                  onClick={() => setActiveTab('recovery')}
                  className="w-full h-10 rounded-xl border border-app-border bg-app-bg hover:bg-app-surface text-app-text text-xs font-semibold cursor-pointer"
                >
                  Regenerate Recovery Codes
                </button>
              </div>
            )}
          </div>
        ) : null}
      </div>
    </div>
  );
};

export default SecuritySettingsModal;
