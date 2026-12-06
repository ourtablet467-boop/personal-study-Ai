import { useState } from 'react';
import {
  AlarmClock,
  ArrowRightLeft,
  Chrome,
  Edit3,
  Globe,
  Laptop,
  Monitor,
  Plus,
  Shield,
  ShieldOff,
  Smartphone,
  Trash2
} from 'lucide-react';
import { DAY_LABELS } from '../lib/models';
import type {
  ActivityCategory,
  AppClassificationRule,
  DevicePlatform,
  DeviceRegistration,
  FocusSessionLease,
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
  onRenameDevice,
  onRevokeDevice,
  onRemoveDevice,
  onTransferLeaseHere,
  onUpsertRule,
  onDeleteRule
}: DevicesPageProps) {
  const [editingId, setEditingId] = useState<string | null>(null);
  const [editName, setEditName] = useState('');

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

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-2xl font-extrabold text-white">Devices, Focus Shield &amp; Sync</h2>
        <p className="text-sm text-nova-muted">
          Manage all 4 NOVA clients, revoke lost browsers/PCs, and configure distraction blocking
          rules.
        </p>
      </div>

      {/* Shared Focus Lease Status */}
      <section className="nova-card space-y-3 border-indigo-500/40 p-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h3 className="text-sm font-bold uppercase tracking-wider text-indigo-300">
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
                  isThis ? 'border-indigo-400/60' : ''
                }`}
              >
                <div className="flex items-start justify-between gap-2">
                  <div className="flex items-start gap-3">
                    <div className="rounded-xl bg-indigo-500/15 p-2.5 text-indigo-300">
                      <Icon className="h-5 w-5" />
                    </div>
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <p className="font-bold text-white">{dev.deviceName}</p>
                        {isThis && (
                          <span className="rounded bg-indigo-500/25 px-1.5 py-0.5 text-[10px] font-bold text-indigo-200">
                            THIS BROWSER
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
            <AlarmClock className="h-4 w-4 text-amber-300" />
            Wake Alarms &amp; Light Routines ({wakeAlarms.length})
          </h3>
          <span className="rounded-full bg-slate-700 px-2.5 py-0.5 text-[11px] font-semibold text-slate-200">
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
                      ? 'border-amber-400/35 bg-nova-surfaceAlt/80'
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
            No wake alarms synced yet. Configure your alarms &amp; 25-minute wake routines on NOVA
            Mobile (Android); desktop/browser clients never schedule wake alarms.
          </p>
        )}
      </section>

      {/* Cross-Platform App & Domain Shield Rules */}
      <section className="nova-card space-y-4 p-5">
        <div>
          <h3 className="flex items-center gap-2 text-base font-bold text-white">
            <Shield className="h-4 w-4 text-indigo-300" /> App &amp; Domain Shield Rules
          </h3>
          <p className="text-xs text-nova-muted">
            Note: <code>youtube.com</code> is kept neutral by default so study lectures work—only
            explicitly added blocked rules are shielded in Chrome Extension &amp; Windows Companion.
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
              className="h-4 w-4 accent-indigo-500"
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
                <Globe className="h-4 w-4 text-indigo-300" />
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
    </div>
  );
}
