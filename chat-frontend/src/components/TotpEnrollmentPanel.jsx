import { useState } from 'react';
import toastHelper from '../utils/toastHelper';
import { getApiErrorMessage } from '../utils/apiError';
import { validateTotpCode } from '../utils/authValidation';

/**
 * Reusable Google Authenticator setup & verification component.
 * Displays QR code, manual setup key with copy button, and 6-digit OTP verification input.
 */
export const TotpEnrollmentPanel = ({
  qrCodeDataUri,
  manualSetupKey,
  accountLabel,
  issuer = 'NexusChat',
  onVerify,
  onCancel,
  submitLabel = 'Verify & Activate Account',
}) => {
  const [totpCode, setTotpCode] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const handleCopyKey = async () => {
    if (!manualSetupKey) return;
    try {
      await navigator.clipboard.writeText(manualSetupKey);
      toastHelper.success('Setup key copied to clipboard.');
    } catch {
      toastHelper.error('Could not copy setup key. Please copy it manually.');
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    const cleanCode = totpCode.trim();
    const validationErr = validateTotpCode(cleanCode);
    if (validationErr) {
      toastHelper.error(validationErr);
      return;
    }

    setSubmitting(true);
    try {
      await onVerify(cleanCode);
      setTotpCode('');
    } catch (error) {
      toastHelper.error(getApiErrorMessage(error, 'Invalid or expired authenticator code.'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <form onSubmit={handleSubmit} className="space-y-4">
      <div>
        <h2 className="text-lg font-semibold text-app-text">Set up Google Authenticator</h2>
        <p className="text-xs text-app-muted mt-1 leading-relaxed">
          Scan this QR code with Google Authenticator (or any compatible TOTP app), then enter the 6-digit code to finish setup.
        </p>
      </div>

      {qrCodeDataUri && (
        <div className="flex flex-col items-center p-4 rounded-xl bg-white border border-app-border">
          <img
            src={qrCodeDataUri}
            alt="Google Authenticator setup QR code"
            className="w-44 h-44 object-contain"
          />
          <span className="text-[11px] text-slate-600 mt-2">
            {issuer}{accountLabel ? ` · ${accountLabel}` : ''}
          </span>
        </div>
      )}

      {manualSetupKey && (
        <div className="space-y-1.5">
          <label className="block text-xs font-semibold text-app-muted">
            Manual setup key (if you cannot scan)
          </label>
          <div className="flex items-center gap-2">
            <code className="flex-1 px-3 py-2 rounded-xl bg-app-bg border border-app-border text-xs font-mono text-app-text break-all select-all">
              {manualSetupKey}
            </code>
            <button
              type="button"
              onClick={handleCopyKey}
              className="px-3 h-9 rounded-xl border border-app-border bg-app-bg hover:bg-app-surface text-xs font-medium text-app-text cursor-pointer shrink-0"
            >
              Copy
            </button>
          </div>
        </div>
      )}

      <div>
        <label htmlFor="totp-verify-code" className="block text-xs font-semibold text-app-muted mb-1.5">
          6-digit verification code
        </label>
        <input
          id="totp-verify-code"
          type="text"
          inputMode="numeric"
          autoComplete="one-time-code"
          maxLength={6}
          value={totpCode}
          onChange={(e) => setTotpCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
          placeholder="000000"
          required
          className="
            w-full h-11 px-4 text-center text-lg font-mono tracking-[0.35em]
            bg-app-bg border border-app-border rounded-xl outline-none
            text-app-text placeholder:text-app-muted
            focus:border-app-primary focus:ring-2 focus:ring-app-primary/20
          "
        />
      </div>

      <button
        type="submit"
        disabled={submitting}
        className="
          w-full h-11 rounded-xl font-semibold text-sm cursor-pointer
          bg-app-primary hover:bg-app-primary-hover
          text-white dark:text-slate-950
          disabled:opacity-60 disabled:cursor-not-allowed
          transition-colors duration-150
        "
      >
        {submitting ? 'Verifying…' : submitLabel}
      </button>

      {onCancel && (
        <button
          type="button"
          onClick={onCancel}
          className="w-full text-xs text-app-muted hover:text-app-text cursor-pointer py-1"
        >
          Cancel
        </button>
      )}
    </form>
  );
};

export default TotpEnrollmentPanel;
