import type { DayOfWeekKey } from './models';

export function formatLocalDateKey(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function todayDateKey(now: Date = new Date()): string {
  return formatLocalDateKey(now);
}

export function dateKeyDaysAgo(daysAgo: number, now: Date = new Date()): string {
  const d = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  d.setDate(d.getDate() - daysAgo);
  return formatLocalDateKey(d);
}

export function trailingDateKeys(days: number, now: Date = new Date()): string[] {
  const safeDays = Math.max(1, days);
  const out: string[] = [];
  for (let offset = safeDays - 1; offset >= 0; offset--) {
    out.push(dateKeyDaysAgo(offset, now));
  }
  return out;
}

export function currentWeekDateKeys(now: Date = new Date()): Record<DayOfWeekKey, string> {
  const d = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  const jsDay = d.getDay(); // 0=Sun..6=Sat
  const offsetFromMonday = jsDay === 0 ? 6 : jsDay - 1;
  d.setDate(d.getDate() - offsetFromMonday);
  const keys: DayOfWeekKey[] = ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'];
  const map = {} as Record<DayOfWeekKey, string>;
  for (const k of keys) {
    map[k] = formatLocalDateKey(d);
    d.setDate(d.getDate() + 1);
  }
  return map;
}

export function dayKeyFromDateKey(dateKey: string): DayOfWeekKey {
  const parts = dateKey.split('-');
  if (parts.length === 3) {
    const y = Number(parts[0]);
    const m = Number(parts[1]);
    const day = Number(parts[2]);
    if (!Number.isNaN(y) && !Number.isNaN(m) && !Number.isNaN(day)) {
      const dt = new Date(y, m - 1, day);
      switch (dt.getDay()) {
        case 1:
          return 'MON';
        case 2:
          return 'TUE';
        case 3:
          return 'WED';
        case 4:
          return 'THU';
        case 5:
          return 'FRI';
        case 6:
          return 'SAT';
        default:
          return 'SUN';
      }
    }
  }
  return 'MON';
}

export function dayKeyToday(now: Date = new Date()): DayOfWeekKey {
  return dayKeyFromDateKey(todayDateKey(now));
}

export function dayEndEpochMsDaysAgo(daysAgo: number, now: Date = new Date()): number {
  const d = new Date(
    now.getFullYear(),
    now.getMonth(),
    now.getDate() - Math.max(0, daysAgo),
    23,
    59,
    59,
    999
  );
  return d.getTime();
}

export function currentMinuteOfDayNow(now: Date = new Date()): number {
  return now.getHours() * 60 + now.getMinutes();
}

export function formatMinutesCompact(minutes: number): string {
  const clamped = Math.max(0, Math.round(minutes));
  const h = Math.floor(clamped / 60);
  const m = clamped % 60;
  if (h <= 0) return `${m}m`;
  if (m === 0) return `${h}h`;
  return `${h}h ${m}m`;
}

export function formatDurationHms(totalSeconds: number): string {
  const clamped = Math.max(0, Math.floor(totalSeconds));
  const hrs = Math.floor(clamped / 3600);
  const mins = Math.floor((clamped % 3600) / 60);
  const secs = clamped % 60;
  if (hrs > 0) {
    return `${String(hrs).padStart(2, '0')}:${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
  }
  return `${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`;
}

export function formatRelativeTime(epochMs: number, nowMs: number = Date.now()): string {
  if (!epochMs || epochMs <= 0) return 'Never synced';
  const diffSec = Math.max(0, Math.floor((nowMs - epochMs) / 1000));
  if (diffSec < 60) return 'Just now';
  if (diffSec < 3600) return `${Math.floor(diffSec / 60)}m ago`;
  if (diffSec < 86400) return `${Math.floor(diffSec / 3600)}h ago`;
  return `${Math.floor(diffSec / 86400)}d ago`;
}
