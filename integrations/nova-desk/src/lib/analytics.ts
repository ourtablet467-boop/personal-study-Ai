import { currentWeekDateKeys, todayDateKey, trailingDateKeys } from './dateUtils';
import type {
  ActivityEvent,
  ActivityEventSource,
  StudyLog,
  StudySubject,
  StudyTopic
} from './models';

export const WINDOWS_BROWSER_EXECUTABLES = new Set([
  'chrome.exe',
  'msedge.exe',
  'brave.exe',
  'firefox.exe',
  'opera.exe',
  'vivaldi.exe',
  'arc.exe',
  'chromium.exe',
  'iexplore.exe'
]);

export type TrendDirection = 'IMPROVING' | 'STEADY' | 'SLIPPING' | 'NO_DATA';

export interface ThirtyDayPoint {
  dateKey: string;
  shortDateLabel: string;
  studiedMinutes: number;
  verifiedFocusMinutes: number;
  manualMinutes: number;
  deviceStudyMinutes: number;
  distractionMinutes: number;
  targetMet: boolean;
}

export interface SubjectDeficit {
  subjectId: string;
  subjectName: string;
  plannedWeeklyMinutes: number;
  actualWeeklyMinutes: number;
  deficitMinutes: number;
}

export interface ActivityTimelineItem {
  id: string;
  dateKey: string;
  sortTimestampMs: number;
  title: string;
  subtitle: string;
  durationSeconds: number;
  source: ActivityEventSource;
  categoryLabel: string;
  isVerified: boolean;
}

export interface FullProgressAnalytics {
  thirtyDayPoints: ThirtyDayPoint[];
  consistency7DayPercent: number;
  consistency30DayPercent: number;
  recent7DayMinutes: number;
  prior7DayMinutes: number;
  weeklyDeltaPercent: number;
  consecutiveMissedTargetDays: number;
  recoveryCountAfterSetbacks: number;
  laggingSubjects: SubjectDeficit[];
  trendDirection: TrendDirection;
  verifiedStudyMinutesWeek: number;
  manualStudyMinutesWeek: number;
  observedStudyMinutesWeek: number;
  deviceDistractionMinutesWeek: number;
  todayVerifiedMinutes: number;
  todayManualMinutes: number;
  todayObservedStudyMinutes: number;
  todayDistractionMinutes: number;
  currentStreakDays: number;
  completedTopicsCount: number;
  timeline: ActivityTimelineItem[];
}

export function effectiveLogSeconds(log: StudyLog): number {
  return log.durationSeconds > 0 ? log.durationSeconds : Math.max(0, log.studiedMinutes) * 60;
}

interface TimeInterval {
  start: number;
  end: number;
}

function mergeClosedIntervals(intervals: TimeInterval[]): TimeInterval[] {
  if (intervals.length === 0) return [];
  const sorted = [...intervals].sort((a, b) => a.start - b.start);
  const merged: TimeInterval[] = [{ start: sorted[0].start, end: sorted[0].end }];
  for (let i = 1; i < sorted.length; i++) {
    const cur = sorted[i];
    const last = merged[merged.length - 1];
    if (cur.start <= last.end) {
      last.end = Math.max(last.end, cur.end);
    } else {
      merged.push({ start: cur.start, end: cur.end });
    }
  }
  return merged;
}

function subtractIntervals(
  wStart: number,
  wEnd: number,
  exclusions: TimeInterval[]
): { uncoveredMs: number; firstStart: number; lastEnd: number } {
  let cursor = wStart;
  let uncoveredMs = 0;
  let firstStart = 0;
  let lastEnd = 0;
  for (const ex of exclusions) {
    if (ex.end <= cursor) continue;
    if (ex.start >= wEnd) break;
    if (ex.start > cursor) {
      const segEnd = Math.min(ex.start, wEnd);
      uncoveredMs += segEnd - cursor;
      if (firstStart === 0) firstStart = cursor;
      lastEnd = segEnd;
    }
    cursor = Math.max(cursor, ex.end);
    if (cursor >= wEnd) break;
  }
  if (cursor < wEnd) {
    uncoveredMs += wEnd - cursor;
    if (firstStart === 0) firstStart = cursor;
    lastEnd = wEnd;
  }
  return { uncoveredMs, firstStart, lastEnd };
}

export function deduplicateActivityEvents(events: ActivityEvent[]): ActivityEvent[] {
  if (events.length === 0) return [];

  const browserIntervalsByDate = new Map<string, TimeInterval[]>();
  for (const ev of events) {
    const isBrowser = ev.eventSource === 'BROWSER_EXTENSION' || ev.platform === 'BROWSER';
    if (
      isBrowser &&
      Number.isFinite(ev.startedAt) &&
      Number.isFinite(ev.endedAt) &&
      ev.startedAt > 0 &&
      ev.endedAt > ev.startedAt
    ) {
      const arr = browserIntervalsByDate.get(ev.dateKey) ?? [];
      arr.push({ start: ev.startedAt, end: ev.endedAt });
      browserIntervalsByDate.set(ev.dateKey, arr);
    }
  }
  for (const [dateKey, list] of browserIntervalsByDate.entries()) {
    browserIntervalsByDate.set(dateKey, mergeClosedIntervals(list));
  }

  const seenKeys = new Set<string>();
  const filtered: ActivityEvent[] = [];

  for (const ev of events) {
    const dedupeKey =
      ev.id && ev.id.trim().length > 0
        ? ev.id
        : `${ev.deviceId}|${ev.dateKey}|${ev.platform}|${ev.applicationIdentifier.toLowerCase()}|${ev.domain.toLowerCase()}|${ev.startedAt}`;
    if (seenKeys.has(dedupeKey)) continue;
    seenKeys.add(dedupeKey);

    const isWindowsBrowser =
      (ev.platform === 'WINDOWS' || ev.eventSource === 'WINDOWS_AGENT') &&
      WINDOWS_BROWSER_EXECUTABLES.has(ev.applicationIdentifier.trim().toLowerCase());

    if (!isWindowsBrowser) {
      filtered.push(ev);
      continue;
    }

    const chromeIntervals = browserIntervalsByDate.get(ev.dateKey);
    if (
      !chromeIntervals ||
      chromeIntervals.length === 0 ||
      !Number.isFinite(ev.startedAt) ||
      !Number.isFinite(ev.endedAt) ||
      ev.startedAt <= 0 ||
      ev.endedAt <= ev.startedAt
    ) {
      const safeDuration = Number.isFinite(ev.durationSeconds)
        ? Math.min(86400, Math.max(0, Math.trunc(ev.durationSeconds)))
        : 0;
      filtered.push({ ...ev, durationSeconds: safeDuration });
      continue;
    }

    const { uncoveredMs, firstStart, lastEnd } = subtractIntervals(
      ev.startedAt,
      ev.endedAt,
      chromeIntervals
    );
    const origSec = Number.isFinite(ev.durationSeconds)
      ? Math.min(86400, Math.max(0, Math.trunc(ev.durationSeconds)))
      : 0;
    const uncoveredSec = Math.min(origSec, Math.floor(uncoveredMs / 1000));
    if (uncoveredSec < 1 || firstStart <= 0 || lastEnd <= firstStart) {
      continue;
    }
    filtered.push({
      ...ev,
      startedAt: firstStart,
      endedAt: lastEnd,
      durationSeconds: uncoveredSec
    });
  }
  return filtered;
}

export function effectiveNonOverlappingSeconds(events: ActivityEvent[]): number {
  if (events.length === 0) return 0;

  // Stage 1: Collapse same-target cumulative rollups sharing startedAt into the max snapshot
  const byTarget = new Map<string, ActivityEvent[]>();
  for (const ev of events) {
    const target = (ev.domain || ev.applicationIdentifier).toLowerCase();
    const key = `${ev.dateKey}|${ev.deviceId}|${ev.platform}|${target}`;
    const list = byTarget.get(key) ?? [];
    list.push(ev);
    byTarget.set(key, list);
  }

  const collapsed: ActivityEvent[] = [];
  for (const bucket of byTarget.values()) {
    const byStart = new Map<number, ActivityEvent[]>();
    for (const ev of bucket) {
      const list = byStart.get(ev.startedAt) ?? [];
      list.push(ev);
      byStart.set(ev.startedAt, list);
    }
    for (const group of byStart.values()) {
      if (group.length === 1) {
        collapsed.push(group[0]);
      } else {
        let best = group[0];
        for (let i = 1; i < group.length; i++) {
          const item = group[i];
          if (item.endedAt > best.endedAt || (item.endedAt === best.endedAt && item.durationSeconds > best.durationSeconds)) {
            best = item;
          }
        }
        collapsed.push(best);
      }
    }
  }

  // Stage 2: Union overlapping [startedAt, endedAt] intervals per (dateKey, deviceId, platform)
  const byDeviceDay = new Map<string, ActivityEvent[]>();
  for (const ev of collapsed) {
    const key = `${ev.dateKey}|${ev.deviceId}|${ev.platform}`;
    const list = byDeviceDay.get(key) ?? [];
    list.push(ev);
    byDeviceDay.set(key, list);
  }

  let totalAllDevices = 0;
  for (const devEvents of byDeviceDay.values()) {
    const withBounds = devEvents.filter((ev) => ev.startedAt > 0 && ev.endedAt > ev.startedAt);
    const unboundedSum = devEvents
      .filter((ev) => ev.startedAt <= 0 || ev.endedAt <= ev.startedAt)
      .reduce((acc, ev) => acc + Math.min(86400, Math.max(0, ev.durationSeconds)), 0);

    let boundedSum = 0;
    if (withBounds.length === 1) {
      boundedSum = Math.min(86400, Math.max(0, withBounds[0].durationSeconds));
    } else if (withBounds.length > 1) {
      const sorted = [...withBounds].sort((a, b) => a.startedAt - b.startedAt);
      let curStart = sorted[0].startedAt;
      let curEnd = sorted[0].endedAt;
      let groupDurationSum = Math.min(86400, Math.max(0, sorted[0].durationSeconds));

      for (let i = 1; i < sorted.length; i++) {
        const item = sorted[i];
        const itemDur = Math.min(86400, Math.max(0, item.durationSeconds));
        if (item.startedAt < curEnd) {
          curEnd = Math.max(curEnd, item.endedAt);
          groupDurationSum += itemDur;
        } else {
          const spanSec = Math.max(0, Math.floor((curEnd - curStart) / 1000));
          boundedSum += spanSec > 0 ? Math.min(groupDurationSum, spanSec) : groupDurationSum;
          curStart = item.startedAt;
          curEnd = item.endedAt;
          groupDurationSum = itemDur;
        }
      }
      const lastSpanSec = Math.max(0, Math.floor((curEnd - curStart) / 1000));
      boundedSum += lastSpanSec > 0 ? Math.min(groupDurationSum, lastSpanSec) : groupDurationSum;
    }

    totalAllDevices += Math.min(86400, boundedSum + unboundedSum);
  }

  return totalAllDevices;
}

export function buildProgressAnalytics(params: {
  subjects: StudySubject[];
  topics: StudyTopic[];
  logs: StudyLog[];
  activityEvents: ActivityEvent[];
  dailyTargetMinutes: number;
  todayKey?: string;
  trailing30Keys?: string[];
  weekDateSet?: Set<string>;
}): FullProgressAnalytics {
  const {
    subjects,
    topics,
    logs,
    activityEvents,
    dailyTargetMinutes,
    todayKey = todayDateKey(),
    trailing30Keys = trailingDateKeys(30),
    weekDateSet = new Set(Object.values(currentWeekDateKeys()))
  } = params;

  const target = Math.max(15, dailyTargetMinutes);
  const deduplicatedEvents = deduplicateActivityEvents(activityEvents);

  const logsByDate = new Map<string, StudyLog[]>();
  for (const log of logs) {
    const arr = logsByDate.get(log.dateKey) ?? [];
    arr.push(log);
    logsByDate.set(log.dateKey, arr);
  }

  const eventsByDate = new Map<string, ActivityEvent[]>();
  for (const ev of deduplicatedEvents) {
    const arr = eventsByDate.get(ev.dateKey) ?? [];
    arr.push(ev);
    eventsByDate.set(ev.dateKey, arr);
  }

  const thirtyDayPoints: ThirtyDayPoint[] = trailing30Keys.map((dateKey) => {
    const dayLogs = logsByDate.get(dateKey) ?? [];
    const dayEvents = eventsByDate.get(dateKey) ?? [];

    let verifiedFocusSec = 0;
    let manualSec = 0;
    let logDistractionMin = 0;

    for (const log of dayLogs) {
      const sec = effectiveLogSeconds(log);
      if (log.source === 'MANUAL') {
        manualSec += sec;
      } else {
        verifiedFocusSec += sec;
      }
      logDistractionMin += Math.max(0, log.distractionMinutes);
    }

    const deviceStudySec = effectiveNonOverlappingSeconds(
      dayEvents.filter((ev) => ev.activityCategory === 'STUDY' || ev.activityCategory === 'PRODUCTIVE')
    );
    const deviceDistractionSec = effectiveNonOverlappingSeconds(
      dayEvents.filter((ev) => ev.activityCategory === 'DISTRACTION' || ev.activityCategory === 'BLOCKED')
    );

    const verifiedMin = Math.floor(verifiedFocusSec / 60);
    const manualMin = Math.floor(manualSec / 60);
    const deviceStudyMin = Math.floor(deviceStudySec / 60);
    const totalStudiedMin = Math.floor((verifiedFocusSec + manualSec) / 60);
    const totalDistractionMin = logDistractionMin + Math.floor(deviceDistractionSec / 60);

    return {
      dateKey,
      shortDateLabel: formatShortDate(dateKey),
      studiedMinutes: totalStudiedMin,
      verifiedFocusMinutes: verifiedMin,
      manualMinutes: manualMin,
      deviceStudyMinutes: deviceStudyMin,
      distractionMinutes: totalDistractionMin,
      targetMet: totalStudiedMin >= target
    };
  });

  const last7 = thirtyDayPoints.slice(-7);
  const prior7 = thirtyDayPoints.slice(-14, -7);

  const daysMet7 = last7.filter((p) => p.targetMet).length;
  const daysMet30 = thirtyDayPoints.filter((p) => p.targetMet).length;
  const consistency7 = Math.floor((daysMet7 * 100) / Math.max(1, last7.length));
  const consistency30 = Math.floor((daysMet30 * 100) / Math.max(1, thirtyDayPoints.length));

  const recent7Min = last7.reduce((a, p) => a + p.studiedMinutes, 0);
  const prior7Min = prior7.reduce((a, p) => a + p.studiedMinutes, 0);
  const deltaPercent =
    prior7Min === 0 && recent7Min > 0
      ? 100
      : prior7Min === 0
      ? 0
      : Math.trunc(((recent7Min - prior7Min) * 100) / prior7Min);

  let consecutiveMissed = 0;
  const completedDays = thirtyDayPoints.filter((p) => p.dateKey < todayKey);
  for (let i = completedDays.length - 1; i >= 0; i--) {
    const point = completedDays[i];
    if (point.studiedMinutes === 0 && !logs.some((l) => l.dateKey <= point.dateKey)) {
      break;
    }
    if (!point.targetMet) {
      consecutiveMissed++;
    } else {
      break;
    }
  }

  const setbackDateSet = new Set(
    logs
      .filter((l) => l.focusOutcome === 'SETBACK' || l.focusOutcome === 'INTERRUPTED')
      .map((l) => l.dateKey)
  );
  let recoveryCount = 0;
  for (let i = 1; i < thirtyDayPoints.length; i++) {
    const prev = thirtyDayPoints[i - 1];
    const curr = thirtyDayPoints[i];
    const prevHadSetback = setbackDateSet.has(prev.dateKey) || prev.distractionMinutes >= 20;
    if (prevHadSetback && curr.studiedMinutes >= 25) recoveryCount++;
  }

  const weekLogs = logs.filter((l) => weekDateSet.has(l.dateKey));
  const elapsedDaysInWeek = Math.min(7, Math.max(1, [...weekDateSet].filter((k) => k <= todayKey).length));

  const laggingSubjects: SubjectDeficit[] = [];
  for (const subject of subjects) {
    const plannedMin = Math.floor(subject.weeklyTargetHours * 60);
    const expectedSoFar = Math.floor(plannedMin * (elapsedDaysInWeek / 7));
    const actualMin = weekLogs
      .filter((l) => l.subjectId === subject.id)
      .reduce((acc, l) => acc + Math.floor(effectiveLogSeconds(l) / 60), 0);
    const deficit = expectedSoFar - actualMin;
    if (deficit >= 25) {
      laggingSubjects.push({
        subjectId: subject.id,
        subjectName: subject.name,
        plannedWeeklyMinutes: plannedMin,
        actualWeeklyMinutes: actualMin,
        deficitMinutes: deficit
      });
    }
  }
  laggingSubjects.sort((a, b) => b.deficitMinutes - a.deficitMinutes);

  const trendDirection: TrendDirection =
    logs.length === 0 && deduplicatedEvents.length === 0
      ? 'NO_DATA'
      : deltaPercent >= 12 || (consistency7 >= 70 && consecutiveMissed === 0)
      ? 'IMPROVING'
      : deltaPercent <= -15 || consecutiveMissed >= 3
      ? 'SLIPPING'
      : 'STEADY';

  const verifiedStudyMinutesWeek = Math.floor(
    weekLogs.filter((l) => l.source !== 'MANUAL').reduce((acc, l) => acc + effectiveLogSeconds(l), 0) / 60
  );
  const manualStudyMinutesWeek = Math.floor(
    weekLogs.filter((l) => l.source === 'MANUAL').reduce((acc, l) => acc + effectiveLogSeconds(l), 0) / 60
  );
  const observedStudyMinutesWeek = Math.floor(
    effectiveNonOverlappingSeconds(
      deduplicatedEvents
        .filter((e) => weekDateSet.has(e.dateKey))
        .filter((e) => e.activityCategory === 'STUDY' || e.activityCategory === 'PRODUCTIVE')
    ) / 60
  );
  const deviceDistractionMinutesWeek = Math.floor(
    effectiveNonOverlappingSeconds(
      deduplicatedEvents
        .filter((e) => weekDateSet.has(e.dateKey))
        .filter((e) => e.activityCategory === 'DISTRACTION' || e.activityCategory === 'BLOCKED')
    ) / 60
  );

  const todayPoint = thirtyDayPoints[thirtyDayPoints.length - 1];

  // Current streak based on verified + logged study minutes (>= 15 min)
  let currentStreakDays = 0;
  for (let i = thirtyDayPoints.length - 1; i >= 0; i--) {
    const p = thirtyDayPoints[i];
    if (p.dateKey === todayKey && p.studiedMinutes < 15) {
      continue;
    }
    if (p.studiedMinutes >= 15) {
      currentStreakDays++;
    } else {
      break;
    }
  }

  const timeline: ActivityTimelineItem[] = [
    ...logs.map((log) => ({
      id: `log_${log.id}`,
      dateKey: log.dateKey,
      sortTimestampMs: log.createdAtMs || dateKeyToEpochMs(log.dateKey),
      title: log.subjectName,
      subtitle: [
        log.topicTitle || null,
        log.focusOutcome,
        log.distractionMinutes > 0 ? `${log.distractionMinutes}m distracted` : null
      ]
        .filter(Boolean)
        .join(' • '),
      durationSeconds: effectiveLogSeconds(log),
      source: log.source,
      categoryLabel: log.source === 'MANUAL' ? 'Self-logged' : 'Verified Focus',
      isVerified: log.source !== 'MANUAL'
    })),
    ...deduplicatedEvents.map((ev) => ({
      id: `evt_${ev.id}`,
      dateKey: ev.dateKey,
      sortTimestampMs: ev.endedAt > 0 ? ev.endedAt : ev.startedAt,
      title: ev.domain || ev.applicationIdentifier,
      subtitle: `${ev.platform} • ${ev.activityCategory}`,
      durationSeconds: ev.durationSeconds,
      source: ev.eventSource,
      categoryLabel: ev.activityCategory,
      isVerified: false
    }))
  ]
    .sort((a, b) => b.sortTimestampMs - a.sortTimestampMs)
    .slice(0, 60);

  return {
    thirtyDayPoints,
    consistency7DayPercent: consistency7,
    consistency30DayPercent: consistency30,
    recent7DayMinutes: recent7Min,
    prior7DayMinutes: prior7Min,
    weeklyDeltaPercent: deltaPercent,
    consecutiveMissedTargetDays: consecutiveMissed,
    recoveryCountAfterSetbacks: recoveryCount,
    laggingSubjects,
    trendDirection,
    verifiedStudyMinutesWeek,
    manualStudyMinutesWeek,
    observedStudyMinutesWeek,
    deviceDistractionMinutesWeek,
    todayVerifiedMinutes: todayPoint?.verifiedFocusMinutes ?? 0,
    todayManualMinutes: todayPoint?.manualMinutes ?? 0,
    todayObservedStudyMinutes: todayPoint?.deviceStudyMinutes ?? 0,
    todayDistractionMinutes: todayPoint?.distractionMinutes ?? 0,
    currentStreakDays,
    completedTopicsCount: topics.filter((t) => t.completed).length,
    timeline
  };
}

function formatShortDate(dateKey: string): string {
  const parts = dateKey.split('-');
  if (parts.length === 3) return `${parts[1]}/${parts[2]}`;
  return dateKey;
}

function dateKeyToEpochMs(dateKey: string): number {
  const parts = dateKey.split('-');
  if (parts.length !== 3) return 0;
  return new Date(Number(parts[0]), Number(parts[1]) - 1, Number(parts[2])).getTime() || 0;
}
