import { useState } from 'react';
import toastHelper from '../utils/toastHelper';

/**
 * Displays one-time recovery codes ONCE and requires explicit confirmation
 * that the user saved them before proceeding.
 */
export const RecoveryCodesPanel = ({ recoveryCodes = [], title = 'Save Your Recovery Codes', onDone, doneLabel = 'Continue to Sign In' }) => {
  const [confirmedSaved, setConfirmedSaved] = useState(false);

  const handleCopyAll = async () => {
    try {
      await navigator.clipboard.writeText(recoveryCodes.join('\n'));
      toastHelper.success('Recovery codes copied to clipboard.');
    } catch {
      toastHelper.error('Could not copy recovery codes. Please save them manually.');
    }
  };

  const handleDownload = () => {
    const content = [
      'NexusChat One-Time Recovery Codes',
      'Keep these codes in a safe place. Each code can be used only once.',
      '',
      ...recoveryCodes,
    ].join('\n');
    const blob = new Blob([content], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = 'nexuschat-recovery-codes.txt';
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-4">
      <div>
        <h2 className="text-lg font-semibold text-app-text">{title}</h2>
        <p className="text-xs text-app-muted mt-1 leading-relaxed">
          Each code works only once and lets you recover your account if you lose Google Authenticator.
          These codes will <span className="font-semibold text-app-text">only be shown once</span>.
        </p>
      </div>

      <div className="grid grid-cols-2 gap-2 p-3 rounded-xl bg-app-bg border border-app-border font-mono text-xs text-app-text select-all">
        {recoveryCodes.map((code) => (
          <div key={code} className="px-2.5 py-1.5 rounded-lg bg-app-surface border border-app-border text-center tracking-wider">
            {code}
          </div>
        ))}
      </div>

      <div className="flex items-center gap-2">
        <button
          type="button"
          onClick={handleCopyAll}
          className="flex-1 h-9 rounded-lg border border-app-border bg-app-bg hover:bg-app-surface text-xs font-medium text-app-text cursor-pointer"
        >
          Copy all codes
        </button>
        <button
          type="button"
          onClick={handleDownload}
          className="flex-1 h-9 rounded-lg border border-app-border bg-app-bg hover:bg-app-surface text-xs font-medium text-app-text cursor-pointer"
        >
          Download .txt
        </button>
      </div>

      <label className="flex items-start gap-2.5 text-xs text-app-muted cursor-pointer select-none">
        <input
          type="checkbox"
          checked={confirmedSaved}
          onChange={(e) => setConfirmedSaved(e.target.checked)}
          className="mt-0.5 rounded border-app-border accent-app-primary cursor-pointer"
        />
        <span>I have saved my recovery codes in a safe place and understand they cannot be viewed again.</span>
      </label>

      <button
        type="button"
        disabled={!confirmedSaved}
        onClick={onDone}
        className="
          w-full h-11 rounded-xl font-semibold text-sm cursor-pointer
          bg-app-primary hover:bg-app-primary-hover
          text-white dark:text-slate-950
          disabled:opacity-50 disabled:cursor-not-allowed
          transition-colors duration-150
        "
      >
        {doneLabel}
      </button>
    </div>
  );
};

export default RecoveryCodesPanel;
