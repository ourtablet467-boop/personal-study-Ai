import type { ReactNode } from 'react';
import {
  Award,
  BookOpen,
  Flame,
  Home,
  Laptop,
  Settings,
  Swords,
  Timer,
  UserCircle2,
  Wifi,
  WifiOff
} from 'lucide-react';
import type { CompanionMood, DeviceRegistration, FocusSessionLease, UserProfile } from '../lib/models';
import { formatDurationHms, formatRelativeTime } from '../lib/dateUtils';
import { computeLeaseLiveElapsedSeconds, isLeaseTerminal } from '../lib/focusLease';
import { NovaMascot } from './NovaMascot';

export type DeskTab =
  | 'home'
  | 'planner'
  | 'focus'
  | 'battle'
  | 'ranks'
  | 'profile'
  | 'devices'
  | 'settings';

interface NavItem {
  id: DeskTab;
  label: string;
  icon: typeof Home;
}

const NAV_ITEMS: NavItem[] = [
  { id: 'home', label: 'Home', icon: Home },
  { id: 'planner', label: 'Planner', icon: BookOpen },
  { id: 'focus', label: 'Focus', icon: Timer },
  { id: 'battle', label: 'Battle', icon: Swords },
  { id: 'ranks', label: 'Ranks', icon: Award },
  { id: 'profile', label: 'Profile', icon: UserCircle2 },
  { id: 'devices', label: 'Devices', icon: Laptop },
  { id: 'settings', label: 'Settings', icon: Settings }
];

interface LayoutShellProps {
  activeTab: DeskTab;
  onSelectTab: (tab: DeskTab) => void;
  profile: UserProfile;
  devices: DeviceRegistration[];
  activeLease: FocusSessionLease | null;
  localDeviceId: string;
  todayVerifiedMin: number;
  streakDays: number;
  isOnline: boolean;
  localFocusSeconds: number;
  isLocalFocusing: boolean;
  mood: CompanionMood;
  statusNote: string;
  children: ReactNode;
}

export function LayoutShell({
  activeTab,
  onSelectTab,
  profile,
  devices,
  activeLease,
  localDeviceId,
  todayVerifiedMin,
  streakDays,
  isOnline,
  localFocusSeconds,
  isLocalFocusing,
  mood,
  statusNote,
  children
}: LayoutShellProps) {
  const nowMs = Date.now();
  const activeCloudLease =
    activeLease && !isLeaseTerminal(activeLease) && activeLease.leaseExpiresAt > nowMs
      ? activeLease
      : null;

  const connectedDevices = devices.filter(
    (d) => d.revokedAt === 0 && nowMs - d.lastSeenAt < 10 * 60 * 1000
  );

  return (
    <div className="min-h-screen bg-nova-bg text-nova-ink">
      {/* Top compact header for <1280px viewports */}
      <header className="sticky top-0 z-30 flex items-center justify-between border-b border-nova-border/80 bg-nova-bg/95 px-4 py-3 backdrop-blur xl:hidden">
        <div className="flex items-center gap-2.5">
          <NovaMascot mood={mood} size={34} reducedMotion={profile.reducedMotionEnabled} />
          <div>
            <p className="text-sm font-bold leading-tight text-white">
              {profile.companionName || 'NOVA'} Desk
            </p>
            <p className="text-xs text-nova-muted">
              {todayVerifiedMin}/{profile.dailyTargetMinutes}m verified
            </p>
          </div>
        </div>
        <div className="flex items-center gap-2">
          <span
            className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-xs font-medium ${
              isOnline ? 'bg-emerald-500/15 text-emerald-300' : 'bg-amber-500/15 text-amber-300'
            }`}
          >
            {isOnline ? <Wifi className="h-3.5 w-3.5" /> : <WifiOff className="h-3.5 w-3.5" />}
            {isOnline ? 'Synced' : 'Offline'}
          </span>
          <span className="inline-flex items-center gap-1 rounded-full bg-amber-500/15 px-2.5 py-1 text-xs font-semibold text-amber-300">
            <Flame className="h-3.5 w-3.5" /> {streakDays}d
          </span>
        </div>
      </header>

      <div className="mx-auto grid max-w-[1440px] grid-cols-1 md:grid-cols-[232px_minmax(0,1fr)] xl:grid-cols-[248px_minmax(0,1fr)_320px]">
        {/* Left Navigation Rail (Tablet + Desktop) */}
        <aside className="hidden border-r border-nova-border/80 bg-nova-surface/60 md:sticky md:top-0 md:flex md:h-screen md:flex-col md:justify-between md:p-4">
          <div className="space-y-6">
            <div className="flex items-center gap-3 px-2 pt-1">
              <NovaMascot mood={mood} size={42} reducedMotion={profile.reducedMotionEnabled} />
              <div>
                <h1 className="text-base font-extrabold tracking-tight text-white">NOVA Desk</h1>
                <p className="text-xs text-nova-muted">Academic Ecosystem</p>
              </div>
            </div>

            <nav aria-label="Primary navigation" className="space-y-1">
              {NAV_ITEMS.map((item) => {
                const Icon = item.icon;
                const active = activeTab === item.id;
                return (
                  <button
                    key={item.id}
                    type="button"
                    onClick={() => onSelectTab(item.id)}
                    aria-current={active ? 'page' : undefined}
                    className={`flex w-full items-center gap-3 rounded-xl px-3.5 py-2.5 text-left text-sm font-semibold transition ${
                      active
                        ? 'bg-indigo-500/20 text-indigo-200 ring-1 ring-indigo-400/50'
                        : 'text-nova-muted hover:bg-nova-surfaceAlt hover:text-white'
                    }`}
                  >
                    <Icon className="h-4 w-4 shrink-0" />
                    <span>{item.label}</span>
                  </button>
                );
              })}
            </nav>
          </div>

          <div className="nova-card-subtle space-y-2 p-3 text-xs">
            <div className="flex items-center justify-between">
              <span className="font-semibold text-nova-ink">{profile.displayName}</span>
              <span
                className={`inline-flex items-center gap-1 font-medium ${
                  isOnline ? 'text-emerald-300' : 'text-amber-300'
                }`}
              >
                {isOnline ? <Wifi className="h-3 w-3" /> : <WifiOff className="h-3 w-3" />}
                {isOnline ? 'Online' : 'Offline'}
              </span>
            </div>
            <p className="text-nova-muted">
              {profile.academicLevel} {profile.examYear} • {profile.xpPoints.toLocaleString()} XP
            </p>
          </div>
        </aside>

        {/* Center Main Workspace */}
        <main className="min-w-0 px-4 py-5 pb-24 sm:px-6 md:pb-8 lg:px-8">
          <div className="mx-auto max-w-4xl space-y-6">{children}</div>
        </main>

        {/* Right Live Companion & Ecosystem Rail (Desktop >= 1280px) */}
        <aside className="hidden border-l border-nova-border/80 bg-nova-surface/40 xl:sticky xl:top-0 xl:flex xl:h-screen xl:flex-col xl:gap-4 xl:overflow-y-auto xl:p-5">
          <div className="nova-card space-y-3 p-4">
            <div className="flex items-center gap-3">
              <NovaMascot mood={mood} size={52} reducedMotion={profile.reducedMotionEnabled} />
              <div>
                <p className="text-sm font-bold text-white">{profile.companionName || 'NOVA'}</p>
                <p className="text-xs text-indigo-300">{profile.accountabilityMode} accountability</p>
              </div>
            </div>
            <p className="rounded-xl bg-nova-bg/70 p-3 text-xs leading-relaxed text-slate-200">
              {statusNote}
            </p>
            <div className="grid grid-cols-2 gap-2 text-xs">
              <div className="rounded-xl bg-nova-surfaceAlt/80 p-2.5">
                <p className="text-nova-muted">Verified Today</p>
                <p className="mt-0.5 text-base font-bold text-emerald-300">
                  {todayVerifiedMin} / {profile.dailyTargetMinutes}m
                </p>
              </div>
              <div className="rounded-xl bg-nova-surfaceAlt/80 p-2.5">
                <p className="text-nova-muted">Focus Streak</p>
                <p className="mt-0.5 text-base font-bold text-amber-300">{streakDays} days</p>
              </div>
            </div>
          </div>

          {/* Active Focus Session Lease Card */}
          <div className="nova-card space-y-3 p-4">
            <div className="flex items-center justify-between">
              <h2 className="text-xs font-bold uppercase tracking-wider text-nova-muted">
                Focus Lease
              </h2>
              <button
                type="button"
                onClick={() => onSelectTab('focus')}
                className="text-xs font-semibold text-indigo-300 hover:text-indigo-200"
              >
                Open Timer
              </button>
            </div>
            {isLocalFocusing ? (
              <div className="rounded-xl border border-indigo-400/40 bg-indigo-500/15 p-3">
                <p className="text-xs font-semibold text-indigo-200">Running on this Desk</p>
                <p className="mt-1 text-lg font-extrabold tabular-nums text-white">
                  {formatDurationHms(localFocusSeconds)}
                </p>
              </div>
            ) : activeCloudLease ? (
              <div className="rounded-xl border border-amber-400/40 bg-amber-500/10 p-3 text-xs">
                <p className="font-semibold text-amber-200">
                  {activeCloudLease.ownerDeviceId === localDeviceId
                    ? 'Active lease owned by this browser'
                    : `Active on ${activeCloudLease.ownerDeviceName} (${activeCloudLease.ownerPlatform})`}
                </p>
                <p className="mt-1 text-slate-300">
                  {activeCloudLease.subjectName} •{' '}
                  {formatDurationHms(computeLeaseLiveElapsedSeconds(activeCloudLease, nowMs))}
                </p>
                <button
                  type="button"
                  onClick={() => onSelectTab('focus')}
                  className="mt-2 font-semibold text-indigo-300 underline-offset-2 hover:underline"
                >
                  Manage or Transfer Here →
                </button>
              </div>
            ) : (
              <p className="text-xs text-nova-muted">
                No cross-device session active. Start a verified focus sprint whenever ready.
              </p>
            )}
          </div>

          {/* Paired Ecosystem Pulse */}
          <div className="nova-card space-y-3 p-4">
            <div className="flex items-center justify-between">
              <h2 className="text-xs font-bold uppercase tracking-wider text-nova-muted">
                Ecosystem Devices ({devices.length})
              </h2>
              <button
                type="button"
                onClick={() => onSelectTab('devices')}
                className="text-xs font-semibold text-indigo-300 hover:text-indigo-200"
              >
                Manage
              </button>
            </div>
            <div className="space-y-2">
              {devices.slice(0, 4).map((dev) => {
                const isLive = dev.revokedAt === 0 && nowMs - dev.lastSeenAt < 10 * 60 * 1000;
                return (
                  <div
                    key={dev.id}
                    className="flex items-center justify-between rounded-xl bg-nova-surfaceAlt/60 px-3 py-2 text-xs"
                  >
                    <div className="min-w-0">
                      <p className="truncate font-semibold text-slate-100">{dev.deviceName}</p>
                      <p className="text-[11px] text-nova-muted">
                        {dev.platform} • {formatRelativeTime(dev.lastSeenAt, nowMs)}
                      </p>
                    </div>
                    <span
                      className={`ml-2 h-2.5 w-2.5 shrink-0 rounded-full ${
                        dev.revokedAt > 0
                          ? 'bg-rose-400'
                          : isLive
                          ? 'bg-emerald-400'
                          : 'bg-slate-500'
                      }`}
                      title={dev.revokedAt > 0 ? 'Revoked' : isLive ? 'Connected' : 'Idle'}
                    />
                  </div>
                );
              })}
              {devices.length === 0 && (
                <p className="text-xs text-nova-muted">
                  {connectedDevices.length === 0 ? 'Syncing device registry...' : ''}
                </p>
              )}
            </div>
          </div>
        </aside>
      </div>

      {/* Bottom Mobile Navigation (<768px) */}
      <nav
        aria-label="Mobile navigation"
        className="fixed bottom-0 left-0 right-0 z-30 flex items-center justify-around border-t border-nova-border bg-nova-surface/95 px-1 py-1.5 backdrop-blur md:hidden"
      >
        {NAV_ITEMS.filter((n) =>
          ['home', 'planner', 'focus', 'battle', 'devices', 'settings'].includes(n.id)
        ).map((item) => {
          const Icon = item.icon;
          const active = activeTab === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => onSelectTab(item.id)}
              className={`flex min-h-[44px] flex-col items-center justify-center rounded-xl px-2.5 py-1 text-[11px] font-semibold ${
                active ? 'text-indigo-300' : 'text-nova-muted'
              }`}
            >
              <Icon className="h-4 w-4" />
              <span className="mt-0.5">{item.label}</span>
            </button>
          );
        })}
      </nav>
    </div>
  );
}
