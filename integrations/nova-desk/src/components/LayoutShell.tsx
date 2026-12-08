import type { ReactNode } from 'react';
import {
  BarChart3,
  BookOpen,
  CalendarDays,
  CheckSquare,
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
import type {
  CompanionMood,
  DeviceRegistration,
  FocusSessionLease,
  TransportMode,
  UserProfile
} from '../lib/models';
import { formatDurationHms, formatRelativeTime } from '../lib/dateUtils';
import { computeLeaseLiveElapsedSeconds, isLeaseTerminal } from '../lib/focusLease';
import { NovaMascot } from './NovaMascot';

export type DeskTab =
  | 'home'
  | 'todo'
  | 'calendar'
  | 'statistics'
  | 'battle'
  | 'planner'
  | 'focus'
  | 'profile'
  | 'devices'
  | 'settings';

interface NavItem {
  id: DeskTab;
  label: string;
  icon: typeof Home;
}

/** Strictly 5 primary YPT-aligned destinations (Statistics and Battle are NEVER merged). */
export const PRIMARY_NAV_ITEMS: NavItem[] = [
  { id: 'home', label: 'Home', icon: Home },
  { id: 'todo', label: 'To-Do', icon: CheckSquare },
  { id: 'calendar', label: 'Calendar', icon: CalendarDays },
  { id: 'statistics', label: 'Statistics', icon: BarChart3 },
  { id: 'battle', label: 'Battle', icon: Swords }
];

const SECONDARY_UTIL_ITEMS: NavItem[] = [
  { id: 'focus', label: 'Focus Mode', icon: Timer },
  { id: 'planner', label: 'Subject Planner', icon: BookOpen },
  { id: 'devices', label: 'Devices & Sync', icon: Laptop },
  { id: 'profile', label: 'Profile & Memory', icon: UserCircle2 },
  { id: 'settings', label: 'Settings & 10-Key AI', icon: Settings }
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
  transportMode?: TransportMode;
  companionConnected?: boolean;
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
  transportMode,
  companionConnected = false,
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

  const effectiveTransport =
    transportMode ?? (isOnline ? 'SECURE_RELAY' : 'OFFLINE');

  return (
    <div className="min-h-screen bg-nova-bg text-nova-ink">
      {/* Top compact header for <1280px viewports */}
      <header className="sticky top-0 z-30 flex items-center justify-between border-b border-nova-border/90 bg-nova-bg/95 px-4 py-2.5 backdrop-blur xl:hidden">
        <div className="flex items-center gap-2.5">
          <NovaMascot mood={mood} size={34} reducedMotion={profile.reducedMotionEnabled} />
          <div>
            <p className="text-sm font-bold leading-tight text-white">
              {profile.companionName || 'NOVA'} Desk
            </p>
            <p className="text-xs text-nova-muted nova-tnum">
              {todayVerifiedMin}/{profile.dailyTargetMinutes}m •{' '}
              {companionConnected ? 'Windows Linked' : effectiveTransport}
            </p>
          </div>
        </div>
        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={() => onSelectTab('devices')}
            className="rounded-lg border border-nova-border bg-nova-surface px-2.5 py-1.5 text-xs font-semibold text-slate-200 hover:border-nova-amber/60"
            title="Devices & Pairing"
          >
            <Laptop className="h-3.5 w-3.5" />
          </button>
          <button
            type="button"
            onClick={() => onSelectTab('settings')}
            className="rounded-lg border border-nova-border bg-nova-surface px-2.5 py-1.5 text-xs font-semibold text-slate-200 hover:border-nova-amber/60"
            title="Settings & 10-Key AI"
          >
            <Settings className="h-3.5 w-3.5" />
          </button>
          <button
            type="button"
            onClick={() => onSelectTab('profile')}
            className="rounded-lg border border-nova-border bg-nova-surface px-2.5 py-1.5 text-xs font-semibold text-slate-200 hover:border-nova-amber/60"
            title="Profile"
          >
            <UserCircle2 className="h-3.5 w-3.5" />
          </button>
          <span className="inline-flex items-center gap-1 rounded-full bg-nova-amber/15 px-2.5 py-1 text-xs font-bold text-nova-amber nova-tnum">
            <Flame className="h-3.5 w-3.5" /> {streakDays}d
          </span>
        </div>
      </header>

      <div className="mx-auto grid max-w-[1440px] grid-cols-1 md:grid-cols-[240px_minmax(0,1fr)] xl:grid-cols-[252px_minmax(0,1fr)_320px]">
        {/* Left Navigation Rail (Tablet + Desktop) */}
        <aside className="hidden border-r border-nova-border/90 bg-nova-surface/75 md:sticky md:top-0 md:flex md:h-screen md:flex-col md:justify-between md:p-4">
          <div className="space-y-5 overflow-y-auto">
            <div className="flex items-center gap-3 px-2 pt-1">
              <NovaMascot mood={mood} size={40} reducedMotion={profile.reducedMotionEnabled} />
              <div>
                <h1 className="text-base font-extrabold tracking-tight text-white">NOVA Desk</h1>
                <p className="text-[11px] font-semibold text-nova-amber">OLED Study Studio</p>
              </div>
            </div>

            <div>
              <p className="mb-1.5 px-3 text-[10px] font-bold uppercase tracking-wider text-nova-muted">
                Primary (5 Tabs)
              </p>
              <nav aria-label="Primary navigation" className="space-y-1">
                {PRIMARY_NAV_ITEMS.map((item) => {
                  const Icon = item.icon;
                  const active = activeTab === item.id;
                  return (
                    <button
                      key={item.id}
                      type="button"
                      onClick={() => onSelectTab(item.id)}
                      aria-current={active ? 'page' : undefined}
                      className={`flex w-full items-center gap-3 rounded-xl px-3.5 py-2.5 text-left text-sm font-bold transition ${
                        active
                          ? 'bg-nova-amber text-[#140B03]'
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

            <div className="border-t border-nova-border/70 pt-3">
              <p className="mb-1.5 px-3 text-[10px] font-bold uppercase tracking-wider text-nova-muted">
                Tools &amp; Ecosystem
              </p>
              <nav aria-label="Ecosystem utilities" className="space-y-1">
                {SECONDARY_UTIL_ITEMS.map((item) => {
                  const Icon = item.icon;
                  const active = activeTab === item.id;
                  return (
                    <button
                      key={item.id}
                      type="button"
                      onClick={() => onSelectTab(item.id)}
                      className={`flex w-full items-center gap-3 rounded-xl px-3.5 py-2 text-left text-xs font-semibold transition ${
                        active
                          ? 'bg-nova-surfaceAlt text-nova-amber ring-1 ring-nova-amber/50'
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
          </div>

          <div className="nova-card-subtle space-y-1.5 p-3 text-xs">
            <div className="flex items-center justify-between">
              <span className="truncate font-semibold text-white">{profile.displayName}</span>
              <span
                className={`inline-flex items-center gap-1 font-semibold ${
                  isOnline ? 'text-emerald-300' : 'text-nova-amber'
                }`}
              >
                {isOnline ? <Wifi className="h-3 w-3" /> : <WifiOff className="h-3 w-3" />}
                {companionConnected ? 'Bridge' : isOnline ? 'Relay' : 'Offline'}
              </span>
            </div>
            <p className="text-[11px] text-nova-muted nova-tnum">
              {profile.academicLevel} {profile.examYear} • {profile.xpPoints.toLocaleString()} XP
            </p>
          </div>
        </aside>

        {/* Center Main Workspace */}
        <main className="min-w-0 px-4 py-5 pb-24 sm:px-6 md:pb-8 lg:px-8">
          <div className="mx-auto max-w-4xl space-y-6">{children}</div>
        </main>

        {/* Right Live Companion & Ecosystem Rail (Desktop >= 1280px) */}
        <aside className="hidden border-l border-nova-border/90 bg-nova-surface/50 xl:sticky xl:top-0 xl:flex xl:h-screen xl:flex-col xl:gap-4 xl:overflow-y-auto xl:p-5">
          <div className="nova-card space-y-3 p-4">
            <div className="flex items-center gap-3">
              <NovaMascot mood={mood} size={50} reducedMotion={profile.reducedMotionEnabled} />
              <div>
                <p className="text-sm font-bold text-white">{profile.companionName || 'NOVA'}</p>
                <p className="text-xs text-nova-amber">{profile.accountabilityMode} mode</p>
              </div>
            </div>
            <p className="rounded-xl bg-nova-bg p-3 text-xs leading-relaxed text-slate-200">
              {statusNote}
            </p>
            <div className="grid grid-cols-2 gap-2 text-xs">
              <div className="rounded-xl bg-nova-surfaceAlt p-2.5">
                <p className="text-nova-muted">Verified Today</p>
                <p className="mt-0.5 font-mono text-base font-bold text-emerald-300 nova-tnum">
                  {todayVerifiedMin}/{profile.dailyTargetMinutes}m
                </p>
              </div>
              <div className="rounded-xl bg-nova-surfaceAlt p-2.5">
                <p className="text-nova-muted">Focus Streak</p>
                <p className="mt-0.5 font-mono text-base font-bold text-nova-amber nova-tnum">
                  {streakDays}d
                </p>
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
                className="text-xs font-bold text-nova-amber hover:underline"
              >
                Open Fullscreen
              </button>
            </div>
            {isLocalFocusing ? (
              <div className="rounded-xl border border-nova-amber/50 bg-nova-amber/15 p-3">
                <p className="text-xs font-bold text-nova-amber">Focusing on this Desk</p>
                <p className="mt-1 font-mono text-xl font-black text-white nova-tnum">
                  {formatDurationHms(localFocusSeconds)}
                </p>
              </div>
            ) : activeCloudLease ? (
              <div className="rounded-xl border border-amber-400/40 bg-amber-500/10 p-3 text-xs">
                <p className="font-semibold text-amber-200">
                  {activeCloudLease.ownerDeviceId === localDeviceId
                    ? 'Active lease owned here'
                    : `Active on ${activeCloudLease.ownerDeviceName}`}
                </p>
                <p className="mt-1 font-mono text-slate-300 nova-tnum">
                  {activeCloudLease.subjectName} •{' '}
                  {formatDurationHms(computeLeaseLiveElapsedSeconds(activeCloudLease, nowMs))}
                </p>
                <button
                  type="button"
                  onClick={() => onSelectTab('focus')}
                  className="mt-2 font-bold text-nova-amber hover:underline"
                >
                  Transfer / Resume →
                </button>
              </div>
            ) : (
              <p className="text-xs text-nova-muted">
                Idle across devices. Tap any subject Play button on Home to lock in.
              </p>
            )}
          </div>

          {/* Paired Ecosystem Pulse */}
          <div className="nova-card space-y-3 p-4">
            <div className="flex items-center justify-between">
              <h2 className="text-xs font-bold uppercase tracking-wider text-nova-muted">
                Devices ({devices.length})
              </h2>
              <button
                type="button"
                onClick={() => onSelectTab('devices')}
                className="text-xs font-bold text-nova-amber hover:underline"
              >
                Pair / Manage
              </button>
            </div>
            <div className="space-y-2">
              {devices.slice(0, 4).map((dev) => {
                const isLive = dev.revokedAt === 0 && nowMs - dev.lastSeenAt < 10 * 60 * 1000;
                return (
                  <div
                    key={dev.id}
                    className="flex items-center justify-between rounded-xl bg-nova-surfaceAlt px-3 py-2 text-xs"
                  >
                    <div className="min-w-0">
                      <p className="truncate font-semibold text-white">{dev.deviceName}</p>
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

      {/* Bottom Floating Pill Dock (<768px) — strictly 5 primary tabs */}
      <nav
        aria-label="Mobile navigation"
        className="fixed bottom-3 left-4 right-4 z-30 flex items-center justify-around rounded-full border border-nova-border bg-nova-surface/95 px-2 py-1.5 shadow-2xl shadow-black/70 backdrop-blur md:hidden"
      >
        {PRIMARY_NAV_ITEMS.map((item) => {
          const Icon = item.icon;
          const active = activeTab === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => onSelectTab(item.id)}
              className={`flex min-h-[44px] flex-col items-center justify-center rounded-full px-3 py-1 text-[11px] font-bold ${
                active ? 'bg-nova-amber/15 text-nova-amber' : 'text-nova-muted'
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
