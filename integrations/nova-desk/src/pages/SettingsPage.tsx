import { useState } from 'react';
import { LogOut, ShieldCheck, Sliders } from 'lucide-react';
import {
  isTrustedDeviceEnabled,
  setTrustedDeviceEnabled
} from '../lib/firebase';
import type { AccountabilityMode, AppLanguage, UserProfile } from '../lib/models';

interface SettingsPageProps {
  profile: UserProfile;
  offlineQueueCount: number;
  onSaveSettings: (patch: Partial<Omit<UserProfile, 'userId'>>) => Promise<void>;
  onSignOut: (preserveOfflineQueue: boolean) => Promise<void>;
}

export function SettingsPage({
  profile,
  offlineQueueCount,
  onSaveSettings,
  onSignOut
}: SettingsPageProps) {
  const [dailyTarget, setDailyTarget] = useState(String(profile.dailyTargetMinutes));
  const [weeklyTarget, setWeeklyTarget] = useState(String(profile.weeklyTargetHours));
  const [language, setLanguage] = useState<AppLanguage>(profile.preferredLanguage);
  const [mode, setMode] = useState<AccountabilityMode>(profile.accountabilityMode);
  const [reducedMotion, setReducedMotion] = useState(profile.reducedMotionEnabled);
  const [soundEnabled, setSoundEnabled] = useState(profile.novaSoundEnabled);
  const [trustDevice, setTrustDevice] = useState(isTrustedDeviceEnabled());
  const [savedMsg, setSavedMsg] = useState<string | null>(null);
  const [signOutConfirmOpen, setSignOutConfirmOpen] = useState(false);

  async function submitSettings(e: React.FormEvent) {
    e.preventDefault();
    await onSaveSettings({
      dailyTargetMinutes: Math.min(720, Math.max(15, Number(dailyTarget) || 120)),
      weeklyTargetHours: Math.min(84, Math.max(1, Number(weeklyTarget) || 14)),
      preferredLanguage: language,
      accountabilityMode: mode,
      reducedMotionEnabled: reducedMotion,
      novaSoundEnabled: soundEnabled
    });
    setSavedMsg('Settings synced to Firestore.');
    setTimeout(() => setSavedMsg(null), 2500);
  }

  function handleTrustToggle(checked: boolean) {
    setTrustedDeviceEnabled(checked);
    setTrustDevice(checked);
    setSavedMsg(
      checked
        ? 'Offline cache opted in. Reload the page to activate IndexedDB persistence.'
        : 'Offline cache disabled. Local persisted caches will clear on reload/sign-out.'
    );
  }

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-2xl font-extrabold text-white">Settings &amp; Privacy</h2>
        <p className="text-sm text-nova-muted">
          Targets, accountability tone, accessibility, and shared-browser cache controls.
        </p>
      </div>

      {savedMsg && (
        <div className="rounded-xl border border-emerald-500/40 bg-emerald-500/15 px-4 py-3 text-xs font-semibold text-emerald-200">
          {savedMsg}
        </div>
      )}

      <form onSubmit={submitSettings} className="nova-card space-y-5 p-6">
        <h3 className="flex items-center gap-2 text-base font-bold text-white">
          <Sliders className="h-4 w-4 text-indigo-300" /> Study &amp; Accountability Preferences
        </h3>

        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <label className="mb-1 block text-xs font-semibold text-nova-muted">
              Daily Target (minutes)
            </label>
            <input
              type="number"
              min={15}
              max={720}
              value={dailyTarget}
              onChange={(e) => setDailyTarget(e.target.value)}
              className="nova-input"
            />
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold text-nova-muted">
              Weekly Target (hours)
            </label>
            <input
              type="number"
              min={1}
              max={84}
              value={weeklyTarget}
              onChange={(e) => setWeeklyTarget(e.target.value)}
              className="nova-input"
            />
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold text-nova-muted">Language</label>
            <select
              value={language}
              onChange={(e) => setLanguage(e.target.value as AppLanguage)}
              className="nova-input"
            >
              <option value="EN">English (EN)</option>
              <option value="BN">বাংলা (BN)</option>
            </select>
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold text-nova-muted">
              Accountability Mode
            </label>
            <select
              value={mode}
              onChange={(e) => setMode(e.target.value as AccountabilityMode)}
              className="nova-input"
            >
              <option value="BALANCED">Balanced</option>
              <option value="STRICT">Strict</option>
              <option value="VERY_STRICT">Very Strict</option>
            </select>
          </div>
        </div>

        <div className="space-y-2.5 text-sm">
          <label className="flex cursor-pointer items-center gap-3">
            <input
              type="checkbox"
              checked={reducedMotion}
              onChange={(e) => setReducedMotion(e.target.checked)}
              className="h-4 w-4 accent-indigo-500"
            />
            <span>Reduced motion (disables mascot animations)</span>
          </label>
          <label className="flex cursor-pointer items-center gap-3">
            <input
              type="checkbox"
              checked={soundEnabled}
              onChange={(e) => setSoundEnabled(e.target.checked)}
              className="h-4 w-4 accent-indigo-500"
            />
            <span>Play soft completion chime when Focus Timer target ends</span>
          </label>
        </div>

        <button type="submit" className="nova-btn-primary">
          Save Preferences
        </button>
      </form>

      {/* Shared Computer Privacy & Trust Toggle */}
      <section className="nova-card space-y-4 p-6">
        <h3 className="flex items-center gap-2 text-base font-bold text-white">
          <ShieldCheck className="h-4 w-4 text-emerald-300" /> Device Trust &amp; Sign Out
        </h3>
        <label className="flex cursor-pointer items-start gap-3 rounded-xl bg-nova-surfaceAlt/60 p-4 text-sm">
          <input
            type="checkbox"
            checked={trustDevice}
            onChange={(e) => handleTrustToggle(e.target.checked)}
            className="mt-1 h-4 w-4 accent-indigo-500"
          />
          <div>
            <p className="font-bold text-white">Trust this device for offline data</p>
            <p className="mt-1 text-xs leading-relaxed text-nova-muted">
              Default is OFF for shared school/library computers. When OFF, Firestore runs in
              memory-only mode. When ON, Firestore caches study records in IndexedDB for faster
              offline loads. Signing out clears auth, IndexedDB, and PWA caches; any unsynced
              offline study logs trigger a confirmation choice before deletion.
            </p>
          </div>
        </label>

        {offlineQueueCount > 0 && (
          <div className="rounded-xl border border-amber-500/40 bg-amber-500/10 px-4 py-3 text-xs text-amber-200">
            <strong>{offlineQueueCount}</strong> pending offline study log(s) have not finished
            syncing to Firestore yet.
          </div>
        )}

        <button
          type="button"
          onClick={() => {
            if (offlineQueueCount > 0) {
              setSignOutConfirmOpen(true);
            } else {
              void onSignOut(false);
            }
          }}
          className="nova-btn-danger"
        >
          <LogOut className="h-4 w-4" /> Sign Out &amp; Purge Local Caches
        </button>

        {signOutConfirmOpen && (
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="signout-queue-warning-title"
            className="space-y-3 rounded-xl border border-amber-500/50 bg-nova-surfaceAlt p-4"
          >
            <h4 id="signout-queue-warning-title" className="text-sm font-bold text-amber-200">
              Unsynced Offline Study Logs ({offlineQueueCount})
            </h4>
            <p className="text-xs leading-relaxed text-nova-muted">
              You have {offlineQueueCount} completed offline focus session(s) waiting to upload to
              Firestore. Choose whether to keep them safely scoped to this Google account for when
              you sign back in, or permanently discard them (recommended only on shared public PCs).
            </p>
            <div className="flex flex-wrap gap-2.5">
              <button
                type="button"
                onClick={() => {
                  setSignOutConfirmOpen(false);
                  void onSignOut(true);
                }}
                className="nova-btn-primary text-xs"
              >
                Keep pending offline logs for this account
              </button>
              <button
                type="button"
                onClick={() => {
                  setSignOutConfirmOpen(false);
                  void onSignOut(false);
                }}
                className="nova-btn-danger text-xs"
              >
                Discard pending offline logs permanently
              </button>
              <button
                type="button"
                onClick={() => setSignOutConfirmOpen(false)}
                className="nova-btn-secondary text-xs"
              >
                Cancel
              </button>
            </div>
          </div>
        )}
      </section>
    </div>
  );
}
