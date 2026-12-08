import { useState } from 'react';
import {
  AlarmClock,
  ArrowRightLeft,
  CheckCircle2,
  Chrome,
  Edit3,
  Globe,
  KeyRound,
  Laptop,
  Link2,
  Monitor,
  Plus,
  Shield,
  ShieldAlert,
  ShieldOff,
  Smartphone,
  Trash2,
  Wifi
} from 'lucide-react';
import type { CompanionHealthInfo } from '../lib/companionBridge';
import { DAY_LABELS } from '../lib/models';
import type {
  ActivityCategory,
  AppClassificationRule,
  DevicePlatform,
  DeviceRegistration,
  FocusSessionLease,
  PairingInvite,
  SecurityAuditEvent,
  TrustedDevice,
  WakeAlarmSummary
} from '../lib/models';
import { formatDurationHms, formatRelativeTime } from '../lib/dateUtils';
import { computeLeaseLiveElapsedSeconds, isLeaseTerminal } from '../lib/focusLease';

interface DevicesPageProps {
  devices: DeviceRegistration[];
  localDeviceId: string;
  activeLease: FocusSessionLease | null;
  appRules: AppClassificationRule[];
  wakeAlarms: WakeAlarmSummary[];
  vaultId?: string;
  trustedDevices?: TrustedDevice[];
  pairingInvites?: PairingInvite[];
  auditLogs?: SecurityAuditEvent[];
  companionHealth?: CompanionHealthInfo | null;
  bridgeToken?: string;
  onSaveBridgeToken?: (token: string) => void;
  onClaimPairingCode?: (codeOrQr: string) => Promise<{ vaultId: string; code: string }>;
  onApproveInvite?: (invite: PairingInvite) => Promise<void>;
  onRevokeTrustedDevice?: (deviceId: string) => Promise<void>;
  onRenameDevice: (deviceId: string, newName: string) => Promise<void>;
  onRevokeDevice: (deviceId: string) => Promise<void>;
  onRemoveDevice: (deviceId: string) => Promise<void>;
  onTransferLeaseHere: (lease: FocusSessionLease) => Promise<void>;
  onUpsertRule: (p: {
    packageOrDomain: string;
    displayLabel: string;
    platform: DevicePlatform;
    category: ActivityCategory;
    shieldBlocked: boolean;
  }) => Promise<void>;
  onDeleteRule: (ruleId: string) => Promise<void>;
}

function platformIcon(platform: DevicePlatform) {
  switch (platform) {
    case 'ANDROID':
      return Smartphone;
    case 'BROWSER':
      return Chrome;
    case 'WINDOWS':
      return Monitor;
    default:
      return Laptop;
  }
}

export function DevicesPage({
  devices,
  localDeviceId,
  activeLease,
  appRules,
  wakeAlarms,
  vaultId = '',
  trustedDevices = [],
  pairingInvites = [],
  auditLogs = [],
  companionHealth = null,
  bridgeToken = '',
  onSaveBridgeToken,
  onClaimPairingCode,
  onApproveInvite,
  onRevokeTrustedDevice,
  onRenameDevice,
  onRevokeDevice,
  onRemoveDevice,
  onTransferLeaseHere,
  onUpsertRule,
  onDeleteRule
}: DevicesPageProps) {
  const [editingId, setEditingId] = useState<string | null>(null);
  const [editName, setEditName] = useState('');
  const [pairCodeInput, setPairCodeInput] = useState('');
  const [pairMsg, setPairMsg] = useState<string | null>(null);
  const [tokenInput, setTokenInput] = useState(bridgeToken);

  // New App/Domain Rule form
  const [ruleTarget, setRuleTarget] = useState('');
  const [ruleLabel, setRuleLabel] = useState('');
  const [rulePlatform, setRulePlatform] = useState<DevicePlatform>('BROWSER');
  const [ruleCategory, setRuleCategory] = useState<ActivityCategory>('DISTRACTION');
  const [ruleBlocked, setRuleBlocked] = useState(true);

  const nowMs = Date.now();
  const activeCloudLease =
    activeLease && !isLeaseTerminal(activeLease) && activeLease.leaseExpiresAt > nowMs
      ? activeLease
      : null;

  async function submitRule(e: React.FormEvent) {
    e.preventDefault();
    if (!ruleTarget.trim()) return;
    await onUpsertRule({
      packageOrDomain: ruleTarget.trim(),
      displayLabel: ruleLabel.trim() || ruleTarget.trim(),
      platform: rulePlatform,
      category: ruleCategory,
      shieldBlocked: ruleBlocked
    });
    setRuleTarget('');
    setRuleLabel('');
  }

  async function submitClaim(e: React.FormEvent) {
    e.preventDefault();
    if (!onClaimPairingCode || !pairCodeInput.trim()) return;
    setPairMsg(null);
    try {
      const res = await onClaimPairingCode(pairCodeInput.trim());
      setPairMsg(
        `Claim submitted for code ${res.code}! Tap Approve on your Android tablet (or below) to trust this laptop.`
      );
      setPairCodeInput('');
    } catch (err) {
      setPairMsg((err as Error).message || 'Pairing claim failed.');
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-2xl font-extrabold text-white">Devices, Owner Vault &amp; Focus Shield</h2>
        <p className="text-sm text-nova-muted">
          Pair your Walpad 8G &amp; HP EliteBook G6 under one cryptographic Owner Vault, connect
          Windows Companion localhost bridge, and configure distraction blocking rules.
        </p>
      </div>

      {/* HP EliteBook G6 Windows Companion Bridge Card */}
      <section className="nova-card space-y-3 border-nova-amber/40 p-5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2.5">
            <Monitor className="h-5 w-5 text-nova-amber" />
            <div>
              <h3 className="text-sm font-bold text-white">
                HP EliteBook G6 Windows Companion Bridge (`127.0.0.1:47831`)
              </h3>
              <p className="text-xs text-nova-muted">
                {companionHealth
                  ? `Linked physical ID: ${companionHealth.deviceId} • LAN ${companionHealth.lanHost}:${companionHealth.lanPort}`
                  : 'Windows Companion HTTP bridge not detected on localhost. Running in standalone Browser mode.'}
              </p>
            </div>
          </div>
          <span
            className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-xs font-bold ${
              companionHealth
                ? 'bg-emerald-500/20 text-emerald-300'
                : 'bg-slate-800 text-nova-muted'
            }`}
          >
            <Wifi className="h-3.5 w-3.5" />
            {companionHealth ? `v${companionHealth.agentVersion} Active` : 'Not Detected'}
          </span>
        </div>

        {onSaveBridgeToken && (
          <div className="flex flex-wrap items-center gap-2 pt-1">
            <KeyRound className="h-4 w-4 text-nova-muted" />
            <input
              type="password"
              value={tokenInput}
              onChange={(e) => setTokenInput(e.target.value)}
              placeholder="Paste Windows Companion Local Bridge Bearer Token (for DPAPI 10-Key AI Vault)..."
              className="nova-input flex-1 py-1.5 text-xs"
            />
            <button
              type="button"
              onClick={() => onSaveBridgeToken(tokenInput)}
              className="nova-btn-secondary py-1.5 text-xs"
            >
              Link Bridge Session
            </button>
          </div>
        )}
      </section>

      {/* Owner Vault QR / 8-Char Pairing + Pending Claims */}
      <section className="nova-card space-y-4 p-5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h3 className="flex items-center gap-2 text-base font-bold text-white">
              <Link2 className="h-4 w-4 text-nova-amber" />
              Cryptographic Device Pairing (ECDSA P-256)
            </h3>
            <p className="text-xs text-nova-muted">
              Vault ID: <code>{vaultId || 'Bootstrapping...'}</code> • Active Physical ID:{' '}
              <code>{localDeviceId}</code>
            </p>
          </div>
        </div>

        {onClaimPairingCode && (
          <form onSubmit={submitClaim} className="flex flex-wrap gap-2.5">
            <input
              type="text"
              value={pairCodeInput}
              onChange={(e) => setPairCodeInput(e.target.value)}
              placeholder="Enter 8-char code from Walpad 8G (e.g. K7M9P2QR) or paste QR JSON..."
              className="nova-input flex-1"
            />
            <button type="submit" className="nova-btn-primary shrink-0">
              Claim Invite &amp; Sign Proof
            </button>
          </form>
        )}

        {pairMsg && (
          <div className="rounded-xl border border-nova-amber/40 bg-nova-amber/10 px-3.5 py-2.5 text-xs text-amber-100">
            {pairMsg}
          </div>
        )}

        <div className="rounded-xl border border-nova-border bg-nova-bg p-3 text-xs text-nova-muted">
          <strong className="text-slate-200">Accountless QR-Only Login Note:</strong> Signing into
          both Walpad 8G and NOVA Desk with your Google account works immediately on Firebase Spark
          (free) via ECDSA device certificates. True zero-Google-login QR session minting across
          unauthenticated devices requires deploying a Firebase Custom Token Minting Cloud Function
          (Firebase Blaze prerequisite).
        </div>

        {/* Pending Claim Approvals */}
        {pairingInvites.filter((i) => i.status === 'CLAIMED').length > 0 && (
          <div className="space-y-2 pt-2">
            <p className="text-xs font-bold uppercase tracking-wider text-nova-amber">
              Pending Pairing Approvals
            </p>
            {pairingInvites
              .filter((i) => i.status === 'CLAIMED')
              .map((inv) => (
                <div
                  key={inv.inviteCode}
                  className="nova-card-subtle flex flex-wrap items-center justify-between gap-3 p-3 text-xs"
                >
                  <div>
                    <p className="font-bold text-white">
                      {inv.claimedByDeviceName} ({inv.claimedByPlatform})
                    </p>
                    <p className="text-nova-muted">
                      Code {inv.inviteCode} • Key proof signed
                    </p>
                  </div>
                  {onApproveInvite && (
                    <button
                      type="button"
                      onClick={() => onApproveInvite(inv)}
                      className="nova-btn-primary py-1.5 text-xs"
                    >
                      <CheckCircle2 className="h-3.5 w-3.5" /> Approve Device
                    </button>
                  )}
                </div>
              ))}
          </div>
        )}

        {/* Trusted Cryptographic Devices List */}
        {trustedDevices.length > 0 && (
          <div className="space-y-2 pt-1">
            <p className="text-xs font-bold uppercase tracking-wider text-nova-muted">
              Trusted Vault Keys ({trustedDevices.length})
            </p>
            <div className="grid gap-2.5 sm:grid-cols-2">
              {trustedDevices.map((td) => (
                <div
                  key={td.deviceId}
                  className="nova-card-subtle flex items-center justify-between gap-2 px-3.5 py-2.5 text-xs"
                >
                  <div className="min-w-0">
                    <p className="truncate font-bold text-white">
                      {td.deviceName}{' '}
                      <span className="font-normal text-nova-muted">({td.platform})</span>
                    </p>
                    <p className="truncate font-mono text-[11px] text-nova-muted">
                      {td.revokedAt > 0
                        ? 'REVOKED'
                        : td.lanHost
                        ? `LAN ${td.lanHost}:${td.lanPort}`
                        : td.pairingMethod}
                    </p>
                  </div>
                  {td.revokedAt === 0 && td.deviceId !== localDeviceId && onRevokeTrustedDevice && (
                    <button
                      type="button"
                      onClick={() => onRevokeTrustedDevice(td.deviceId)}
                      className="nova-btn-danger py-1 text-xs"
                    >
                      Revoke Key
                    </button>
                  )}
                </div>
              ))}
            </div>
          </div>
        )}
      </section>

      {/* Shared Focus Lease Status */}
      <section className="nova-card space-y-3 border-nova-border p-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h3 className="text-sm font-bold uppercase tracking-wider text-nova-amber">
              Cross-Device Focus Lease
            </h3>
            {activeCloudLease ? (
              <p className="mt-1 text-sm text-white">
                Held by <strong>{activeCloudLease.ownerDeviceName}</strong> (
                {activeCloudLease.ownerPlatform}) • {activeCloudLease.subjectName} •{' '}
                {formatDurationHms(computeLeaseLiveElapsedSeconds(activeCloudLease, nowMs))}
              </p>
            ) : (
              <p className="mt-1 text-sm text-nova-muted">
                No active Focus Lease right now across Android or Desktop.
              </p>
            )}
          </div>
          {activeCloudLease && activeCloudLease.ownerDeviceId !== localDeviceId && (
            <button
              type="button"
              onClick={() => onTransferLeaseHere(activeCloudLease)}
              className="nova-btn-primary"
            >
              <ArrowRightLeft className="h-4 w-4" /> Transfer to This Device
            </button>
          )}
        </div>
      </section>

      {/* Registered Ecosystem Devices */}
      <section className="nova-card space-y-4 p-5">
        <h3 className="text-base font-bold text-white">
          Paired Ecosystem Devices ({devices.length})
        </h3>
        <div className="grid gap-3 sm:grid-cols-2">
          {devices.map((dev) => {
            const Icon = platformIcon(dev.platform);
            const isThis = dev.deviceId === localDeviceId;
            const isRevoked = dev.revokedAt > 0;
            const isLive = !isRevoked && nowMs - dev.lastSeenAt < 10 * 60 * 1000;

            const statusBadge = isRevoked
              ? { label: 'Revoked', cls: 'bg-rose-500/20 text-rose-200' }
              : dev.monitoringPaused
              ? { label: 'Monitoring Paused', cls: 'bg-amber-500/20 text-amber-200' }
              : dev.permissionStatus === 'DENIED'
              ? { label: 'Permission Denied', cls: 'bg-rose-500/20 text-rose-200' }
              : isLive
              ? { label: 'Connected', cls: 'bg-emerald-500/20 text-emerald-200' }
              : { label: 'Idle / Offline', cls: 'bg-slate-700 text-slate-200' };

            return (
              <div
                key={dev.id}
                className={`nova-card-subtle space-y-3 p-4 ${
                  isThis ? 'border-nova-amber/60' : ''
                }`}
              >
                <div className="flex items-start justify-between gap-2">
                  <div className="flex items-start gap-3">
                    <div className="rounded-xl bg-nova-amber/15 p-2.5 text-nova-amber">
                      <Icon className="h-5 w-5" />
                    </div>
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <p className="font-bold text-white">{dev.deviceName}</p>
                        {isThis && (
                          <span className="rounded bg-nova-amber/20 px-1.5 py-0.5 text-[10px] font-bold text-nova-amber">
                            THIS DEVICE
                          </span>
                        )}
                      </div>
                      <p className="text-xs text-nova-muted">
                        {dev.platform} • v{dev.appVersion} • {formatRelativeTime(dev.lastSeenAt, nowMs)}
                      </p>
                    </div>
                  </div>
                  <span className={`rounded-full px-2.5 py-0.5 text-[11px] font-bold ${statusBadge.cls}`}>
                    {statusBadge.label}
                  </span>
                </div>

                {editingId === dev.deviceId ? (
                  <div className="flex gap-2">
                    <input
                      type="text"
                      value={editName}
                      onChange={(e) => setEditName(e.target.value)}
                      className="nova-input py-1.5 text-xs"
                    />
                    <button
                      type="button"
                      onClick={async () => {
                        if (editName.trim()) await onRenameDevice(dev.deviceId, editName.trim());
                        setEditingId(null);
                      }}
                      className="nova-btn-primary py-1.5 text-xs"
                    >
                      Save
                    </button>
                  </div>
                ) : (
                  <div className="flex flex-wrap gap-2 pt-1">
                    <button
                      type="button"
                      onClick={() => {
                        setEditingId(dev.deviceId);
                        setEditName(dev.deviceName);
                      }}
                      className="nova-btn-secondary py-1.5 text-xs"
                    >
                      <Edit3 className="h-3.5 w-3.5" /> Rename
                    </button>
                    {!isRevoked && !isThis && (
                      <button
                        type="button"
                        onClick={() => onRevokeDevice(dev.deviceId)}
                        className="nova-btn-danger py-1.5 text-xs"
                      >
                        <ShieldOff className="h-3.5 w-3.5" /> Revoke
                      </button>
                    )}
                    {!isThis && (
                      <button
                        type="button"
                        onClick={() => onRemoveDevice(dev.deviceId)}
                        className="nova-btn-secondary py-1.5 text-xs text-rose-300"
                      >
                        <Trash2 className="h-3.5 w-3.5" /> Remove
                      </button>
                    )}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </section>

      {/* Read-Only Android Wake Alarms Mirror */}
      <section className="nova-card space-y-3 p-5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h3 className="flex items-center gap-2 text-base font-bold text-white">
            <AlarmClock className="h-4 w-4 text-nova-amber" />
            Wake Alarms &amp; Light Routines ({wakeAlarms.length})
          </h3>
          <span className="rounded-full bg-slate-800 px-2.5 py-0.5 text-[11px] font-semibold text-slate-200">
            Read-Only Android Mirror
          </span>
        </div>
        {wakeAlarms.length > 0 ? (
          <div className="grid gap-2.5 sm:grid-cols-2">
            {wakeAlarms.map((alarm) => {
              const studyAudioLabel =
                alarm.studyMusicName.trim() || alarm.musicTrack.replace(/_/g, ' ');
              return (
                <div
                  key={alarm.alarmId}
                  className={`rounded-xl border p-3.5 text-xs ${
                    alarm.enabled
                      ? 'border-nova-amber/35 bg-nova-surfaceAlt/80'
                      : 'border-white/5 bg-nova-surfaceAlt/40 opacity-75'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <p className="font-bold text-white">
                      {String(alarm.hour % 12 || 12)}:
                      {String(alarm.minute).padStart(2, '0')}{' '}
                      {alarm.hour < 12 ? 'AM' : 'PM'} — {alarm.label}
                    </p>
                    <span
                      className={`rounded-full px-2 py-0.5 text-[10px] font-bold ${
                        alarm.enabled
                          ? 'bg-emerald-500/20 text-emerald-200'
                          : 'bg-slate-700 text-slate-300'
                      }`}
                    >
                      {alarm.enabled ? 'Enabled' : 'Disabled'}
                    </span>
                  </div>
                  <p className="mt-1.5 text-nova-muted">
                    Days: {alarm.repeatDays.map((d) => DAY_LABELS[d]).join(', ') || 'One-shot'} •{' '}
                    Light:{' '}
                    {alarm.lightRoutineEnabled
                      ? `${alarm.lightRoutineMinutes}m @ ${alarm.lightThresholdLux} lux`
                      : 'Off'}
                  </p>
                  <p className="mt-1 text-nova-muted">
                    Ringtone: <span className="text-slate-200">{alarm.alarmSoundName}</span> • Study
                    Audio:{' '}
                    <span className="text-slate-200">
                      {alarm.musicEnabled ? studyAudioLabel : 'Muted'}
                    </span>
                  </p>
                  <p className="mt-1 text-[11px] text-nova-muted">
                    Scheduled exclusively on Android device{' '}
                    <code>{alarm.primaryDeviceId || 'primary'}</code>.
                  </p>
                </div>
              );
            })}
          </div>
        ) : (
          <p className="text-xs text-nova-muted">
            No wake alarms synced yet. Configure your alarms on NOVA Mobile (Android); desktop
            clients never schedule wake alarms.
          </p>
        )}
      </section>

      {/* Cross-Platform App & Domain Shield Rules */}
      <section className="nova-card space-y-4 p-5">
        <div>
          <h3 className="flex items-center gap-2 text-base font-bold text-white">
            <Shield className="h-4 w-4 text-nova-amber" /> App &amp; Domain Shield Rules
          </h3>
          <p className="text-xs text-nova-muted">
            <code>youtube.com</code> stays neutral by default so study lectures work—only explicitly
            added blocked rules are shielded in Chrome Extension &amp; Windows Companion.
          </p>
        </div>

        <form onSubmit={submitRule} className="grid gap-2.5 sm:grid-cols-5">
          <input
            type="text"
            value={ruleTarget}
            onChange={(e) => setRuleTarget(e.target.value)}
            placeholder="e.g. instagram.com or steam.exe"
            className="nova-input sm:col-span-2"
          />
          <input
            type="text"
            value={ruleLabel}
            onChange={(e) => setRuleLabel(e.target.value)}
            placeholder="Display label"
            className="nova-input"
          />
          <select
            value={rulePlatform}
            onChange={(e) => setRulePlatform(e.target.value as DevicePlatform)}
            className="nova-input"
          >
            <option value="BROWSER">Chrome Extension</option>
            <option value="WINDOWS">Windows (.exe)</option>
            <option value="ANDROID">Android App</option>
          </select>
          <div className="flex items-center gap-2">
            <select
              value={ruleCategory}
              onChange={(e) => setRuleCategory(e.target.value as ActivityCategory)}
              className="nova-input"
            >
              <option value="BLOCKED">Blocked</option>
              <option value="DISTRACTION">Distraction</option>
              <option value="STUDY">Study</option>
              <option value="PRODUCTIVE">Productive</option>
              <option value="NEUTRAL">Neutral</option>
            </select>
            <button type="submit" className="nova-btn-primary shrink-0">
              <Plus className="h-4 w-4" /> Add
            </button>
          </div>
          <label className="flex items-center gap-2 text-xs text-nova-muted sm:col-span-5">
            <input
              type="checkbox"
              checked={ruleBlocked}
              onChange={(e) => setRuleBlocked(e.target.checked)}
              className="h-4 w-4 accent-nova-amber"
            />
            Block during Focus Shield sessions across paired extension/companion
          </label>
        </form>

        <div className="space-y-2">
          {appRules.map((rule) => (
            <div
              key={rule.id}
              className="flex items-center justify-between gap-3 rounded-xl bg-nova-surfaceAlt/60 px-3.5 py-2.5 text-xs"
            >
              <div className="flex items-center gap-2.5">
                <Globe className="h-4 w-4 text-nova-amber" />
                <div>
                  <p className="font-bold text-white">
                    {rule.displayLabel}{' '}
                    <span className="font-mono font-normal text-nova-muted">
                      ({rule.packageOrDomain})
                    </span>
                  </p>
                  <p className="text-[11px] text-nova-muted">
                    {rule.platform} • {rule.category} •{' '}
                    {rule.shieldBlocked ? 'Shield Blocked' : 'Classification Only'}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => onDeleteRule(rule.id)}
                className="rounded-lg p-1.5 text-slate-400 hover:bg-rose-500/15 hover:text-rose-300"
              >
                <Trash2 className="h-4 w-4" />
              </button>
            </div>
          ))}
          {appRules.length === 0 && (
            <p className="text-xs text-nova-muted">No custom cross-platform rules configured yet.</p>
          )}
        </div>
      </section>

      {/* Security Audit Trail */}
      {auditLogs.length > 0 && (
        <section className="nova-card space-y-2.5 p-5">
          <h3 className="flex items-center gap-2 text-sm font-bold text-white">
            <ShieldAlert className="h-4 w-4 text-nova-amber" /> Cryptographic Security Audit Log
          </h3>
          {auditLogs.slice(0, 8).map((ev) => (
            <div key={ev.id} className="nova-card-subtle flex items-center justify-between px-3 py-2 text-xs">
              <div>
                <p className="font-semibold text-white">{ev.summary}</p>
                <p className="text-[11px] text-nova-muted">
                  {ev.eventType} • {formatRelativeTime(ev.occurredAtMs, nowMs)}
                </p>
              </div>
            </div>
          ))}
        </section>
      )}
    </div>
  );
}
