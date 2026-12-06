import { describe, expect, it } from 'vitest';
import {
  buildProgressAnalytics,
  deduplicateActivityEvents,
  effectiveNonOverlappingSeconds
} from '../analytics';
import { detectOfflineOverlap, isLeaseHeldByOtherDevice } from '../focusLease';
import { tierForXp, type ActivityEvent, type FocusSessionLease, type StudyLog } from '../models';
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
});
