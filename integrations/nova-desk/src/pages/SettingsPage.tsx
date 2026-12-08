import { useEffect, useState } from 'react';
import { Bot, KeyRound, LogOut, Plus, ShieldCheck, Sliders, Sparkles, Trash2 } from 'lucide-react';
import {
  deleteCompanionAiSlot,
  listCompanionAiSlots,
  routeCompanionAiPrompt,
  upsertCompanionAiSlot,
  type BridgeAiSlotMeta,
  type CompanionHealthInfo
} from '../lib/companionBridge';
import {
  isTrustedDeviceEnabled,
  setTrustedDeviceEnabled
} from '../lib/firebase';
import type { AccountabilityMode, AppLanguage, UserProfile } from '../lib/models';

interface SettingsPageProps {
  profile: UserProfile;
  offlineQueueCount: number;
  companionHealth?: CompanionHealthInfo | null;
  bridgeToken?: string;
  onSaveBridgeToken?: (token: string) => void;
  onSaveSettings: (patch: Partial<Omit<UserProfile, 'userId'>>) => Promise<void>;
  onSignOut: (preserveOfflineQueue: boolean) => Promise<void>;
}

export function SettingsPage({
  profile,
  offlineQueueCount,
  companionHealth = null,
  bridgeToken = '',
  onSaveBridgeToken,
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

  // 10-Slot Multi-Key AI Vault (stored strictly in Windows DPAPI via localhost bridge)
  const [slots, setSlots] = useState<BridgeAiSlotMeta[]>([]);
  const [slotsStatus, setSlotsStatus] = useState<string>('');
  const [tokenInput, setTokenInput] = useState(bridgeToken);
  const [slotLabel, setSlotLabel] = useState('');
  const [slotKind, setSlotKind] = useState<BridgeAiSlotMeta['providerKind']>('GEMINI');
  const [slotModel, setSlotModel] = useState('gemini-2.5-flash');
  const [slotApiKey, setSlotApiKey] = useState('');
  const [slotTasks, setSlotTasks] = useState<string[]>([
    'chat',
    'nudge',
    'weekly_analysis',
    'wake_msg'
  ]);
  const [testResult, setTestResult] = useState<string>('');

  async function refreshSlots(tok = bridgeToken) {
    if (!tok) {
      setSlotsStatus('Link your Windows Companion Bearer Token to manage up to 10 DPAPI-encrypted AI API keys.');
      return;
    }
    const res = await listCompanionAiSlots(tok);
    if (res.ok) {
      setSlots(res.slots);
      setSlotsStatus(`${res.slots.length}/10 slots encrypted in Windows DPAPI (zero keys in browser storage).`);
    } else {
      setSlotsStatus(res.error || 'Could not reach Windows Companion AI Vault.');
    }
  }

  useEffect(() => {
    void refreshSlots(bridgeToken);
  }, [bridgeToken]);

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

  async function handleAddAiSlot(e: React.FormEvent) {
    e.preventDefault();
    if (!slotLabel.trim() || !slotApiKey.trim()) return;
    const defaultUrl =
      slotKind === 'GEMINI'
        ? 'https://generativelanguage.googleapis.com/v1beta'
        : slotKind === 'GROQ_COMPATIBLE'
        ? 'https://api.groq.com/openai/v1'
        : slotKind === 'OPENROUTER'
        ? 'https://openrouter.ai/api/v1'
        : 'https://api.openai.com/v1';

    const res = await upsertCompanionAiSlot(
      {
        label: slotLabel.trim(),
        providerKind: slotKind,
        modelName: slotModel.trim() || 'gemini-2.5-flash',
        baseUrl: defaultUrl,
        apiKey: slotApiKey.trim(),
        priorityOrder: slots.length,
        assignedTasks: slotTasks
      },
      bridgeToken
    );
    if (res.ok) {
      setSlotLabel('');
      setSlotApiKey('');
      await refreshSlots(bridgeToken);
      setSavedMsg('AI API Key sealed inside Windows DPAPI.');
    } else {
      setSavedMsg(res.error || 'Failed to save AI slot.');
    }
  }

  async function handleTestFailover() {
    setTestResult('Routing test prompt through eligible DPAPI slots...');
    const res = await routeCompanionAiPrompt(
      { prompt: 'Reply in 6 words: NOVA ready for study.', task: 'chat' },
      bridgeToken
    );
    if (res.ok) {
      setTestResult(`Success via ${res.usedSlotId} (${res.usedModel}): ${res.text}`);
      await refreshSlots(bridgeToken);
    } else {
      setTestResult(`Failover report: ${res.error}`);
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-2xl font-extrabold text-white">Settings, 10-Key AI Vault &amp; Privacy</h2>
        <p className="text-sm text-nova-muted">
          Targets, accountability tone, DPAPI 10-slot Gemini/OpenAI-compatible failover, and
          shared-browser cache controls.
        </p>
      </div>

      {savedMsg && (
        <div className="rounded-xl border border-emerald-500/40 bg-emerald-500/15 px-4 py-3 text-xs font-semibold text-emerald-200">
          {savedMsg}
        </div>
      )}

      {/* 10-Slot Multi-Key AI Vault */}
      <section className="nova-card space-y-4 border-nova-amber/40 p-6">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h3 className="flex items-center gap-2 text-base font-bold text-white">
              <Bot className="h-4 w-4 text-nova-amber" /> 10-Slot AI Provider Vault &amp; Auto-Router
            </h3>
            <p className="text-xs text-nova-muted">{slotsStatus}</p>
          </div>
          <span className="rounded-full bg-nova-surfaceAlt px-3 py-1 text-xs font-bold text-nova-amber">
            {companionHealth ? 'DPAPI Active' : 'Connect Companion'}
          </span>
        </div>

        {onSaveBridgeToken && (
          <div className="flex flex-wrap items-center gap-2">
            <KeyRound className="h-4 w-4 text-nova-muted" />
            <input
              type="password"
              value={tokenInput}
              onChange={(e) => setTokenInput(e.target.value)}
              placeholder="Local Bridge Bearer Token..."
              className="nova-input flex-1 py-1.5 text-xs"
            />
            <button
              type="button"
              onClick={() => onSaveBridgeToken(tokenInput)}
              className="nova-btn-secondary py-1.5 text-xs"
            >
              Unlock Vault
            </button>
            <button
              type="button"
              onClick={handleTestFailover}
              disabled={!bridgeToken}
              className="nova-btn-primary py-1.5 text-xs"
            >
              <Sparkles className="h-3.5 w-3.5" /> Test Auto-Route
            </button>
          </div>
        )}

        {testResult && (
          <div className="rounded-xl bg-nova-bg p-3 text-xs text-slate-200">{testResult}</div>
        )}

        <form onSubmit={handleAddAiSlot} className="grid gap-2.5 sm:grid-cols-12">
          <input
            type="text"
            value={slotLabel}
            onChange={(e) => setSlotLabel(e.target.value)}
            placeholder="Slot Label (e.g. Gemini Key #1)"
            className="nova-input sm:col-span-3"
          />
          <select
            value={slotKind}
            onChange={(e) => {
              const k = e.target.value as BridgeAiSlotMeta['providerKind'];
              setSlotKind(k);
              setSlotModel(
                k === 'GEMINI'
                  ? 'gemini-2.5-flash'
                  : k === 'GROQ_COMPATIBLE'
                  ? 'llama-3.3-70b-versatile'
                  : 'gpt-4o-mini'
              );
            }}
            className="nova-input sm:col-span-3"
          >
            <option value="GEMINI">Google Gemini API</option>
            <option value="OPENAI_COMPATIBLE">OpenAI-Compatible</option>
            <option value="GROQ_COMPATIBLE">Groq / Fast LLM</option>
            <option value="OPENROUTER">OpenRouter</option>
          </select>
          <input
            type="text"
            value={slotModel}
            onChange={(e) => setSlotModel(e.target.value)}
            placeholder="Model ID"
            className="nova-input sm:col-span-2"
          />
          <input
            type="password"
            value={slotApiKey}
            onChange={(e) => setSlotApiKey(e.target.value)}
            placeholder="Paste API key (DPAPI only)..."
            className="nova-input sm:col-span-3"
          />
          <button
            type="submit"
            disabled={!bridgeToken || slots.length >= 10}
            className="nova-btn-primary sm:col-span-1"
            title="Seal Key in DPAPI"
          >
            <Plus className="h-4 w-4" />
          </button>
          <div className="flex flex-wrap items-center gap-3 text-xs text-nova-muted sm:col-span-12">
            <span>Tasks:</span>
            {(['chat', 'nudge', 'weekly_analysis', 'wake_msg'] as const).map((t) => {
              const checked = slotTasks.includes(t);
              return (
                <label key={t} className="inline-flex items-center gap-1.5">
                  <input
                    type="checkbox"
                    checked={checked}
                    onChange={(e) =>
                      setSlotTasks((prev) =>
                        e.target.checked ? [...prev, t] : prev.filter((x) => x !== t)
                      )
                    }
                    className="h-3.5 w-3.5 accent-nova-amber"
                  />
                  {t}
                </label>
              );
            })}
          </div>
        </form>

        <div className="space-y-2">
          {slots.map((s) => (
            <div
              key={s.slotId}
              className="nova-card-subtle flex flex-wrap items-center justify-between gap-2 px-3.5 py-2.5 text-xs"
            >
              <div>
                <p className="font-bold text-white">
                  {s.label}{' '}
                  <span className="font-mono text-nova-amber">{s.maskedKeyPreview}</span>
                </p>
                <p className="text-[11px] text-nova-muted">
                  {s.providerKind} • {s.modelName} • OK:{s.successCount} Fail:{s.failureCount}
                  {s.lastError ? ` • Last err: ${s.lastError}` : ''}
                </p>
              </div>
              <button
                type="button"
                onClick={async () => {
                  await deleteCompanionAiSlot(s.slotId, bridgeToken);
                  await refreshSlots(bridgeToken);
                }}
                className="rounded-lg p-1.5 text-slate-400 hover:text-rose-300"
              >
                <Trash2 className="h-4 w-4" />
              </button>
            </div>
          ))}
        </div>
      </section>

      <form onSubmit={submitSettings} className="nova-card space-y-5 p-6">
        <h3 className="flex items-center gap-2 text-base font-bold text-white">
          <Sliders className="h-4 w-4 text-nova-amber" /> Study &amp; Accountability Preferences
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
              className="h-4 w-4 accent-nova-amber"
            />
            <span>Reduced motion (disables mascot animations)</span>
          </label>
          <label className="flex cursor-pointer items-center gap-3">
            <input
              type="checkbox"
              checked={soundEnabled}
              onChange={(e) => setSoundEnabled(e.target.checked)}
              className="h-4 w-4 accent-nova-amber"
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
            className="mt-1 h-4 w-4 accent-nova-amber"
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
