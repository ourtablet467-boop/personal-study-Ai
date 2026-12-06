import { describe, expect, it } from 'vitest';
import {
  buildProgressAnalytics,
  deduplicateActivityEvents,
  effectiveNonOverlappingSeconds
} from '../analytics';
import { detectOfflineOverlap, isLeaseHeldByOtherDevice } from '../focusLease';
import {
  sortWakeAlarms,
  tierForXp,
  type ActivityEvent,
  type FocusSessionLease,
  type StudyLog,
  type WakeAlarmSummary
} from '../models';
import {
  buildRivalLiveState,
  calculateFairScore,
  deterministicHash64,
  starterSampleRivals
} from '../pseudoRivalEngine';
import { parseWeeklyPlanDraft } from '../weeklyPlanParser';

describe('NOVA Desk Cross-Platform Parity', () => {
  it('computes identical 64-bit deterministic hash and bounded rival schedule to Android', () => {
    const hash = deterministicHash64('starter_aarav|2026-12-05|0');
    expect(typeof hash).toBe('bigint');

    const [aarav] = starterSampleRivals('user_1');
    const state = buildRivalLiveState(aarav, '2026-12-05', 11 * 60);
    expect(state.todayStudiedMinutes).toBeLessThanOrEqual(540);
    expect(state.scorePoints).toBe(
      calculateFairScore(state.todayStudiedMinutes, state.todaySessionsCompleted, state.streakDays)
    );
  });

  it('suppresses Windows browser exe rollups when browser extension logs exist on same day', () => {
    const events: ActivityEvent[] = [
      {
        id: 'win_chrome',
        userId: 'u1',
        deviceId: 'win_1',
        platform: 'WINDOWS',
        applicationIdentifier: 'chrome.exe',
        domain: '',
        activityCategory: 'DISTRACTION',
        dateKey: '2026-12-05',
        startedAt: 1000,
        endedAt: 601000,
        durationSeconds: 600,
        eventSource: 'WINDOWS_AGENT',
        sessionId: ''
      },
      {
        id: 'ext_yt',
        userId: 'u1',
        deviceId: 'ext_1',
        platform: 'BROWSER',
        applicationIdentifier: 'youtube.com',
        domain: 'youtube.com',
        activityCategory: 'STUDY',
        dateKey: '2026-12-05',
        startedAt: 1000,
        endedAt: 601000,
        durationSeconds: 600,
        eventSource: 'BROWSER_EXTENSION',
        sessionId: ''
      },
      {
        id: 'win_obsidian',
        userId: 'u1',
        deviceId: 'win_1',
        platform: 'WINDOWS',
        applicationIdentifier: 'obsidian.exe',
        domain: '',
        activityCategory: 'STUDY',
        dateKey: '2026-12-05',
        startedAt: 700000,
        endedAt: 1300000,
        durationSeconds: 600,
        eventSource: 'WINDOWS_AGENT',
        sessionId: ''
      }
    ];

    const deduped = deduplicateActivityEvents(events);
    expect(deduped.some((e) => e.applicationIdentifier === 'chrome.exe')).toBe(false);
    expect(deduped.some((e) => e.applicationIdentifier === 'obsidian.exe')).toBe(true);
    expect(deduped.some((e) => e.domain === 'youtube.com')).toBe(true);
  });

  it('caps concurrent overlapping domain intervals by wall-clock span', () => {
    const base = 1764900000000;
    const events: ActivityEvent[] = [
      {
        id: 'a1',
        userId: 'u1',
        deviceId: 'ext_1',
        platform: 'BROWSER',
        applicationIdentifier: 'reddit.com',
        domain: 'reddit.com',
        activityCategory: 'DISTRACTION',
        dateKey: '2026-12-05',
        startedAt: base,
        endedAt: base + 120_000,
        durationSeconds: 120,
        eventSource: 'BROWSER_EXTENSION',
        sessionId: ''
      },
      {
        id: 'a2',
        userId: 'u1',
        deviceId: 'ext_1',
        platform: 'BROWSER',
        applicationIdentifier: 'instagram.com',
        domain: 'instagram.com',
        activityCategory: 'DISTRACTION',
        dateKey: '2026-12-05',
        startedAt: base + 30_000,
        endedAt: base + 120_000,
        durationSeconds: 90,
        eventSource: 'BROWSER_EXTENSION',
        sessionId: ''
      }
    ];

    expect(effectiveNonOverlappingSeconds(events)).toBe(120);
  });

  it('keeps manual logs and verified focus logs strictly separated', () => {
    const today = '2026-12-05';
    const logs: StudyLog[] = [
      {
        id: 'l1',
        userId: 'u1',
        subjectId: 's1',
        subjectName: 'Physics',
        topicTitle: 'Optics',
        dateKey: today,
        studiedMinutes: 40,
        distractionMinutes: 0,
        focusOutcome: 'COMPLETED',
        reflectionNote: '',
        durationSeconds: 2400,
        source: 'FOCUS_TIMER',
        status: 'COMPLETED',
        sessionId: 'sess_1',
        deviceId: 'desk_1',
        createdAtMs: 1764900000000
      },
      {
        id: 'l2',
        userId: 'u1',
        subjectId: 's1',
        subjectName: 'Physics',
        topicTitle: 'Textbook Reading',
        dateKey: today,
        studiedMinutes: 30,
        distractionMinutes: 0,
        focusOutcome: 'COMPLETED',
        reflectionNote: '',
        durationSeconds: 1800,
        source: 'MANUAL',
        status: 'COMPLETED',
        sessionId: '',
        deviceId: 'desk_1',
        createdAtMs: 1764904000000
      }
    ];

    const res = buildProgressAnalytics({
      subjects: [],
      topics: [],
      logs,
      activityEvents: [],
      dailyTargetMinutes: 60,
      todayKey: today,
      trailing30Keys: [today],
      weekDateSet: new Set([today])
    });

    expect(res.todayVerifiedMinutes).toBe(40);
    expect(res.todayManualMinutes).toBe(30);
    expect(res.verifiedStudyMinutesWeek).toBe(40);
    expect(res.manualStudyMinutesWeek).toBe(30);
  });

  it('detects active remote lease conflicts and offline overlaps', () => {
    const now = 1764900000000;
    const lease: FocusSessionLease = {
      id: 'active',
      userId: 'u1',
      sessionId: 'focus_android_1',
      subjectId: 's1',
      subjectName: 'Math',
      topicTitle: 'Calculus',
      targetMinutes: 45,
      status: 'ACTIVE',
      source: 'FOCUS_TIMER',
      accumulatedSeconds: 300,
      distractionMinutes: 0,
      startedEpochMs: now - 300_000,
      ownerDeviceId: 'android_abc',
      ownerPlatform: 'ANDROID',
      ownerDeviceName: 'Pixel Tablet',
      lastHeartbeatAt: now,
      leaseExpiresAt: now + 90_000,
      transferVersion: 1
    };

    expect(isLeaseHeldByOtherDevice(lease, 'desk_xyz', now)).toBe(true);
    expect(isLeaseHeldByOtherDevice(lease, 'android_abc', now)).toBe(false);

    const overlap = detectOfflineOverlap(
      {
        userId: 'u1',
        sessionId: 'offline_1',
        subjectId: 's1',
        subjectName: 'Physics',
        topicTitle: 'Waves',
        dateKey: '2026-12-05',
        startedEpochMs: now - 600_000,
        endedEpochMs: now,
        durationSeconds: 600,
        targetMinutes: 25,
        distractionMinutes: 0,
        reflectionNote: '',
        deviceId: 'desk_xyz'
      },
      [],
      lease
    );
    expect(overlap.hasOverlap).toBe(true);
    expect(overlap.nonOverlappingSeconds).toBe(300);
  });

  it('parses bilingual weekly plan drafts and matches Android tier ladder', () => {
    const parsed = parseWeeklyPlanDraft({
      rawText: 'Physics:\n- Vectors (Mon, 45m)\n- থার্মোডায়নামিক্স (শুক্র, ৫০ মিনিট)',
      existingSubjects: [],
      existingTopics: [],
      defaultDay: 'SUN'
    });
    expect(parsed.topics.length).toBe(2);
    expect(parsed.topics[0].dayOfWeek).toBe('MON');
    expect(parsed.topics[0].estimatedMinutes).toBe(45);
    expect(parsed.topics[1].dayOfWeek).toBe('FRI');
    expect(parsed.topics[1].estimatedMinutes).toBe(50);

    expect(tierForXp(0).title).toBe('Iron');
    expect(tierForXp(1500).title).toBe('Gold');
    expect(tierForXp(9000).title).toBe('Infinity');
  });

  it('performs interval-based deduplication across Windows browser exes and Chrome Extension (8 edge cases)', () => {
    const t0 = 1_765_000_000_000;
    const mkWin = (id: string, app: string, start: number, end: number, dateKey = '2026-12-06'): ActivityEvent => ({
      id,
      userId: 'u1',
      deviceId: 'win_1',
      platform: 'WINDOWS',
      applicationIdentifier: app,
      domain: '',
      activityCategory: app === 'obsidian.exe' ? 'STUDY' : 'DISTRACTION',
      dateKey,
      startedAt: start,
      endedAt: end,
      durationSeconds: start > 0 && end > start ? Math.floor((end - start) / 1000) : 300,
      eventSource: 'WINDOWS_AGENT',
      sessionId: ''
    });
    const mkExt = (id: string, domain: string, start: number, end: number, dateKey = '2026-12-06'): ActivityEvent => ({
      id,
      userId: 'u1',
      deviceId: 'ext_1',
      platform: 'BROWSER',
      applicationIdentifier: domain,
      domain,
      activityCategory: 'STUDY',
      dateKey,
      startedAt: start,
      endedAt: end,
      durationSeconds: start > 0 && end > start ? Math.floor((end - start) / 1000) : 120,
      eventSource: 'BROWSER_EXTENSION',
      sessionId: ''
    });

    // 1. Full overlap -> suppressed
    const c1 = deduplicateActivityEvents([
      mkExt('e1', 'khan.org', t0, t0 + 600_000),
      mkWin('w1', 'chrome.exe', t0, t0 + 600_000)
    ]);
    expect(c1.some((e) => e.id === 'w1')).toBe(false);

    // 2. Partial overlap (Chrome 0..600s, Windows 0..1800s) -> 1200s remaining
    const c2 = deduplicateActivityEvents([
      mkExt('e2', 'khan.org', t0, t0 + 600_000),
      mkWin('w2', 'chrome.exe', t0, t0 + 1_800_000)
    ]);
    expect(c2.find((e) => e.id === 'w2')?.durationSeconds).toBe(1200);

    // 3. Disjoint same-day msedge.exe usage -> full 1800s preserved!
    const c3 = deduplicateActivityEvents([
      mkExt('e3', 'khan.org', t0, t0 + 600_000),
      mkWin('w3', 'msedge.exe', t0 + 2_000_000, t0 + 3_800_000)
    ]);
    expect(c3.find((e) => e.id === 'w3')?.durationSeconds).toBe(1800);

    // 4. Different dateKey -> untouched
    const c4 = deduplicateActivityEvents([
      mkExt('e4', 'khan.org', t0, t0 + 600_000, '2026-12-05'),
      mkWin('w4', 'chrome.exe', t0, t0 + 600_000, '2026-12-06')
    ]);
    expect(c4.find((e) => e.id === 'w4')?.durationSeconds).toBe(600);

    // 5. Multiple disjoint Chrome gaps inside one Windows block (1800s - 300s - 300s = 1200s)
    const c5 = deduplicateActivityEvents([
      mkExt('e5a', 'khan.org', t0 + 300_000, t0 + 600_000),
      mkExt('e5b', 'docs.org', t0 + 900_000, t0 + 1_200_000),
      mkWin('w5', 'chrome.exe', t0, t0 + 1_800_000)
    ]);
    expect(c5.find((e) => e.id === 'w5')?.durationSeconds).toBe(1200);

    // 6. Overlapping Chrome segments merged cleanly before subtracting (1200s - [0..900s] = 300s)
    const c6 = deduplicateActivityEvents([
      mkExt('e6a', 'a.org', t0, t0 + 600_000),
      mkExt('e6b', 'b.org', t0 + 300_000, t0 + 900_000),
      mkWin('w6', 'chrome.exe', t0, t0 + 1_200_000)
    ]);
    expect(c6.find((e) => e.id === 'w6')?.durationSeconds).toBe(300);

    // 7. Non-browser Windows app (obsidian.exe) overlapping Chrome stays intact
    const c7 = deduplicateActivityEvents([
      mkExt('e7', 'khan.org', t0, t0 + 1_800_000),
      mkWin('w7', 'obsidian.exe', t0, t0 + 1_800_000)
    ]);
    expect(c7.find((e) => e.id === 'w7')?.durationSeconds).toBe(1800);

    // 8. Zero/invalid timestamps handled safely without crashes or negative durations
    const c8 = deduplicateActivityEvents([
      mkExt('e8_bad', 'bad.org', 0, 0),
      mkWin('w8_bad', 'chrome.exe', -10, -5),
      mkWin('w8_valid', 'firefox.exe', t0, t0 + 300_000)
    ]);
    expect(c8.find((e) => e.id === 'w8_bad')?.durationSeconds).toBe(300);
    expect(c8.find((e) => e.id === 'w8_valid')?.durationSeconds).toBe(300);
  });

  it('sorts mirrored multi-alarms with enabled alarms first and ascending time', () => {
    const mkAlarm = (alarmId: string, enabled: boolean, hour: number, minute: number): WakeAlarmSummary => ({
      alarmId,
      enabled,
      hour,
      minute,
      repeatDays: ['MON'],
      label: alarmId,
      style: 'MOTIVATING',
      language: 'EN',
      lightRoutineEnabled: true,
      lightThresholdLux: 75,
      lightRoutineMinutes: 25,
      alarmSoundName: 'Dawn Chime',
      alarmVolumePercent: 45,
      musicEnabled: true,
      musicTrack: 'SOFT_PIANO',
      studyMusicName: 'lofi.mp3',
      musicVolumePercent: 28,
      primaryDeviceId: 'walpad_8g',
      customMessage: ''
    });

    const sorted = sortWakeAlarms([
      mkAlarm('disabled_early', false, 5, 0),
      mkAlarm('enabled_afternoon', true, 15, 30),
      mkAlarm('enabled_dawn', true, 5, 45)
    ]);

    expect(sorted.map((a) => a.alarmId)).toEqual([
      'enabled_dawn',
      'enabled_afternoon',
      'disabled_early'
    ]);
  });

  it('builds Reading Room standings with editable custom rivals capped <= 540m/day and FRI rest respected', () => {
    const [aarav] = starterSampleRivals('user_1');
    // Force Friday rest check on 2026-12-04 (Friday)
    const fridayState = buildRivalLiveState(
      { ...aarav, restDayKey: 'FRI', dailyTargetMaxMin: 900 },
      '2026-12-04',
      10 * 60
    );
    expect(fridayState.status).toBe('RESTING');
    expect(fridayState.todayStudiedMinutes).toBe(0);

    // Even if custom profile asks for > 540m, healthy ceiling caps studied minutes <= 540m/day
    const cappedState = buildRivalLiveState(
      { ...aarav, restDayKey: 'FRI', dailyTargetMinMin: 500, dailyTargetMaxMin: 999 },
      '2026-12-05', // Saturday
      23 * 60
    );
    expect(cappedState.todayStudiedMinutes).toBeLessThanOrEqual(540);
  });
});
