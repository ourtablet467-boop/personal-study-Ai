import {
  currentMinuteOfDayNow,
  currentWeekDateKeys,
  dateKeyDaysAgo,
  dayEndEpochMsDaysAgo,
  dayKeyFromDateKey,
  todayDateKey
} from './dateUtils';
import { effectiveLogSeconds } from './analytics';
import type {
  PseudoRivalPreset,
  PseudoRivalProfile,
  PseudoRivalStatus,
  ReadingRoomFilter,
  RivalAvatarStyle,
  RivalDifficulty,
  RivalStudyWindow,
  StudyLog,
  StudySubject,
  StudyTopic,
  UserProfile
} from './models';

export const MAX_HEALTHY_DAILY_MINUTES = 540;

export const DIFFICULTY_DEFAULTS: Record<
  RivalDifficulty,
  { label: string; minMin: number; maxMin: number; weeklyHours: number; consistency: number }
> = {
  EASY: { label: 'Easy', minMin: 90, maxMin: 165, weeklyHours: 10, consistency: 62 },
  MODERATE: { label: 'Moderate', minMin: 150, maxMin: 240, weeklyHours: 18, consistency: 76 },
  COMPETITIVE: { label: 'Competitive', minMin: 220, maxMin: 330, weeklyHours: 28, consistency: 84 },
  VERY_COMPETITIVE: { label: 'Very Competitive', minMin: 290, maxMin: 440, weeklyHours: 38, consistency: 90 }
};

export const PRESET_DEFAULTS: Record<
  PseudoRivalPreset,
  {
    label: string;
    summary: string;
    window: RivalStudyWindow;
    sessionMin: number;
    sessionMax: number;
    breakMin: number;
    difficulty: RivalDifficulty;
  }
> = {
  THE_CONSISTENT_ONE: {
    label: 'The Consistent One',
    summary: 'Steady daily blocks, rarely misses planned days.',
    window: 'MORNING',
    sessionMin: 40,
    sessionMax: 55,
    breakMin: 10,
    difficulty: 'COMPETITIVE'
  },
  THE_DEEP_WORKER: {
    label: 'The Deep Worker',
    summary: 'Longer uninterrupted concept & problem-solving sprints.',
    window: 'AFTERNOON',
    sessionMin: 60,
    sessionMax: 90,
    breakMin: 15,
    difficulty: 'COMPETITIVE'
  },
  THE_SCIENCE_SPECIALIST: {
    label: 'The Science Specialist',
    summary: 'Focused on Physics, Chemistry, Math & Biology mastery.',
    window: 'EVENING',
    sessionMin: 45,
    sessionMax: 75,
    breakMin: 12,
    difficulty: 'VERY_COMPETITIVE'
  },
  THE_BALANCED_SCHOLAR: {
    label: 'The Balanced Scholar',
    summary: 'Healthy rotation of subjects with guaranteed weekly rest.',
    window: 'MIXED',
    sessionMin: 35,
    sessionMax: 50,
    breakMin: 10,
    difficulty: 'MODERATE'
  },
  THE_UNPREDICTABLE_COMPETITOR: {
    label: 'The Unpredictable Competitor',
    summary: 'Alternates high-energy bursts with lighter rest days.',
    window: 'LATE_NIGHT',
    sessionMin: 30,
    sessionMax: 80,
    breakMin: 12,
    difficulty: 'MODERATE'
  }
};

export const WINDOW_HOURS: Record<RivalStudyWindow, { label: string; startHour: number; endHour: number }> = {
  MORNING: { label: 'Early Morning (06:30–12:30)', startHour: 6, endHour: 12 },
  AFTERNOON: { label: 'Afternoon (13:00–18:30)', startHour: 13, endHour: 18 },
  EVENING: { label: 'Evening (17:00–22:30)', startHour: 17, endHour: 22 },
  LATE_NIGHT: { label: 'Night Desk (19:30–23:30)', startHour: 19, endHour: 23 },
  MIXED: { label: 'Split Day (Morning + Evening)', startHour: 8, endHour: 22 }
};

export interface PseudoRivalLiveState {
  rival: PseudoRivalProfile;
  status: PseudoRivalStatus;
  currentSubject: string;
  currentBlockElapsedMin: number;
  currentBlockTargetMin: number;
  todayStudiedMinutes: number;
  weekStudiedMinutes: number;
  overallStudiedMinutes: number;
  todaySessionsCompleted: number;
  streakDays: number;
  scorePoints: number;
  subjectMinutes: Record<string, number>;
}

export interface ReadingRoomParticipant {
  id: string;
  displayName: string;
  nickname: string;
  isCurrentUser: boolean;
  isPseudoRival: boolean;
  status: PseudoRivalStatus;
  activeSubject: string;
  sessionElapsedMin: number;
  sessionTargetMin: number;
  periodStudiedMinutes: number;
  streakDays: number;
  scorePoints: number;
  colorThemeIndex: number;
  avatarStyle: RivalAvatarStyle;
  goalNote: string;
  rank: number;
}

export function rivalSubjectList(rival: PseudoRivalProfile): string[] {
  const list = rival.subjectsCsv
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
  return list.length > 0 ? list : ['Physics', 'Chemistry', 'Higher Math'];
}

export function calculateFairScore(
  studiedMinutes: number,
  completedSessionsOrTopics: number,
  streakDays: number
): number {
  const boundedMin = Math.max(0, studiedMinutes);
  const tier1 = Math.min(240, boundedMin);
  const tier2 = Math.min(120, Math.max(0, boundedMin - 240)) * 0.5;
  const tier3 = Math.max(0, boundedMin - 360) * 0.25;
  const minuteScore = Math.round(tier1 + tier2 + tier3);
  const taskBonus = Math.max(0, completedSessionsOrTopics) * 5;
  const streakBonus = Math.min(14, Math.max(0, streakDays)) * 3;
  return minuteScore + taskBonus + streakBonus;
}

export function deterministicHash64(input: string): bigint {
  let h = BigInt.asIntN(64, -0x340d631b7bdddcdbn);
  for (let i = 0; i < input.length; i++) {
    h = BigInt.asIntN(64, h ^ BigInt(input.charCodeAt(i)));
    h = BigInt.asIntN(64, h * 0x100000001b3n);
  }
  return h;
}

class DeterministicRng64 {
  private state: bigint;
  constructor(seed: bigint) {
    this.state = BigInt.asIntN(64, seed);
  }
  nextInt(bound: number): number {
    if (bound <= 1) return 0;
    this.state = BigInt.asIntN(
      64,
      this.state * 6364136223846793005n + 1442695040888963407n
    );
    const positive = Number((BigInt.asUintN(64, this.state) >> 16n) & 0x7fffffffn);
    return positive % bound;
  }
}

interface SimBlock {
  startMinuteOfDay: number;
  studyEndMinuteOfDay: number;
  breakEndMinuteOfDay: number;
  subjectName: string;
  studyMinutes: number;
}

function buildDailyScheduleBlocks(params: {
  rng: DeterministicRng64;
  subjects: string[];
  totalTargetMin: number;
  sessionMin: number;
  sessionMax: number;
  breakMin: number;
  window: RivalStudyWindow;
}): SimBlock[] {
  const { rng, subjects, totalTargetMin, sessionMin, sessionMax, breakMin, window } = params;
  const result: SimBlock[] = [];
  let remaining = totalTargetMin;
  const startHour = WINDOW_HOURS[window]?.startHour ?? 8;
  let cursorMinute = Math.min(1260, Math.max(390, startHour * 60 + rng.nextInt(45)));
  const hardNightCutoff = 23 * 60 + 25;
  let idx = rng.nextInt(subjects.length);

  while (remaining >= 15 && cursorMinute + 20 <= hardNightCutoff) {
    const rawDur = sessionMin + rng.nextInt(Math.max(0, sessionMax - sessionMin) + 1);
    const dur = Math.min(rawDur, remaining, hardNightCutoff - cursorMinute);
    if (dur < 15) break;
    const subj = subjects[idx % subjects.length];
    const studyEnd = cursorMinute + dur;
    const breakEnd = Math.min(hardNightCutoff, studyEnd + breakMin);
    result.push({
      startMinuteOfDay: cursorMinute,
      studyEndMinuteOfDay: studyEnd,
      breakEndMinuteOfDay: breakEnd,
      subjectName: subj,
      studyMinutes: dur
    });
    remaining -= dur;
    const gapAfterBreak =
      window === 'MIXED' && result.length === 2 ? 150 + rng.nextInt(90) : rng.nextInt(25);
    cursorMinute = breakEnd + gapAfterBreak;
    idx++;
  }
  return result;
}

function simulateSingleDay(
  rival: PseudoRivalProfile,
  dateKey: string,
  dayOffsetFromToday: number,
  currentMinuteOfDay: number,
  nowDate: Date
) {
  const subjects = rivalSubjectList(rival);
  if (rival.paused || rival.archived) {
    return {
      minutesSoFar: 0,
      completedSessions: 0,
      status: 'INACTIVE' as PseudoRivalStatus,
      currentSubject: subjects[0],
      currentBlockElapsedMin: 0,
      currentBlockTargetMin: 45,
      subjectMinutesSoFar: {} as Record<string, number>
    };
  }
  if (rival.historyResetEpochMs > 0 && dayOffsetFromToday > 0) {
    const dayEndEpoch = dayEndEpochMsDaysAgo(dayOffsetFromToday, nowDate);
    if (dayEndEpoch < rival.historyResetEpochMs) {
      return {
        minutesSoFar: 0,
        completedSessions: 0,
        status: 'RESTING' as PseudoRivalStatus,
        currentSubject: subjects[0],
        currentBlockElapsedMin: 0,
        currentBlockTargetMin: 45,
        subjectMinutesSoFar: {} as Record<string, number>
      };
    }
  }

  const seed = deterministicHash64(`${rival.id}|${dateKey}|${rival.historyResetEpochMs}`);
  const rng = new DeterministicRng64(seed);
  const dayOfWeek = dayKeyFromDateKey(dateKey);
  const isDesignatedRestDay = rival.restDayKey.toUpperCase() === dayOfWeek;
  const consistencyRoll = rng.nextInt(100);
  const clampedConsistency = Math.min(96, Math.max(20, Math.trunc(rival.consistencyPercent)));
  const isMissedDay = consistencyRoll >= clampedConsistency;

  if (isDesignatedRestDay || isMissedDay) {
    return {
      minutesSoFar: 0,
      completedSessions: 0,
      status: 'RESTING' as PseudoRivalStatus,
      currentSubject: 'Rest & Recovery',
      currentBlockElapsedMin: 0,
      currentBlockTargetMin: 30,
      subjectMinutesSoFar: {} as Record<string, number>
    };
  }

  const minTarget = Math.min(420, Math.max(30, Math.trunc(rival.dailyTargetMinMin)));
  const maxTarget = Math.min(MAX_HEALTHY_DAILY_MINUTES, Math.max(minTarget, Math.trunc(rival.dailyTargetMaxMin)));
  const rawTarget = minTarget + rng.nextInt(Math.max(0, maxTarget - minTarget) + 1);

  const varPct = Math.min(45, Math.max(0, Math.trunc(rival.variabilityPercent)));
  const swing = varPct > 0 ? rng.nextInt(varPct * 2 + 1) - varPct : 0;
  const dailyMinutesTarget = Math.min(
    MAX_HEALTHY_DAILY_MINUTES,
    Math.max(25, Math.round((rawTarget * (100 + swing)) / 100))
  );

  const sessionMin = Math.min(90, Math.max(20, Math.trunc(rival.sessionMinMinutes)));
  const sessionMax = Math.min(95, Math.max(sessionMin, Math.trunc(rival.sessionMaxMinutes)));
  const breakMin = Math.min(20, Math.max(5, Math.trunc(rival.breakMinutes)));

  const blocks = buildDailyScheduleBlocks({
    rng,
    subjects,
    totalTargetMin: dailyMinutesTarget,
    sessionMin,
    sessionMax,
    breakMin,
    window: rival.preferredStudyWindow
  });

  let minutesSoFar = 0;
  let completedSessions = 0;
  let status: PseudoRivalStatus = 'RESTING';
  let activeSubject = subjects[0];
  let blockElapsed = 0;
  let blockTarget = sessionMin;
  const subjectBreakdown: Record<string, number> = {};

  for (const block of blocks) {
    if (currentMinuteOfDay >= block.studyEndMinuteOfDay) {
      minutesSoFar += block.studyMinutes;
      completedSessions++;
      subjectBreakdown[block.subjectName] = (subjectBreakdown[block.subjectName] ?? 0) + block.studyMinutes;
      if (currentMinuteOfDay < block.breakEndMinuteOfDay) {
        status = 'ON_BREAK';
        activeSubject = block.subjectName;
        blockElapsed = currentMinuteOfDay - block.studyEndMinuteOfDay;
        blockTarget = breakMin;
      } else {
        status = 'SESSION_COMPLETED';
        activeSubject = block.subjectName;
        blockElapsed = block.studyMinutes;
        blockTarget = block.studyMinutes;
      }
    } else if (currentMinuteOfDay >= block.startMinuteOfDay && currentMinuteOfDay < block.studyEndMinuteOfDay) {
      const elapsed = Math.max(1, currentMinuteOfDay - block.startMinuteOfDay);
      minutesSoFar += elapsed;
      subjectBreakdown[block.subjectName] = (subjectBreakdown[block.subjectName] ?? 0) + elapsed;
      status = 'STUDYING';
      activeSubject = block.subjectName;
      blockElapsed = elapsed;
      blockTarget = block.studyMinutes;
    }
  }

  const firstStart = blocks[0]?.startMinuteOfDay ?? 480;
  if (currentMinuteOfDay < firstStart || currentMinuteOfDay >= 23 * 60 + 30) {
    if (status !== 'STUDYING' && status !== 'ON_BREAK') {
      status = 'RESTING';
    }
  }

  return {
    minutesSoFar: Math.min(MAX_HEALTHY_DAILY_MINUTES, minutesSoFar),
    completedSessions,
    status,
    currentSubject: activeSubject,
    currentBlockElapsedMin: blockElapsed,
    currentBlockTargetMin: blockTarget,
    subjectMinutesSoFar: subjectBreakdown
  };
}

export function buildRivalLiveState(
  rival: PseudoRivalProfile,
  todayKey: string = todayDateKey(),
  currentMinuteOfDay: number = currentMinuteOfDayNow(),
  nowDate: Date = new Date()
): PseudoRivalLiveState {
  const weekKeys = new Set(Object.values(currentWeekDateKeys(nowDate)));
  const subjectTotals: Record<string, number> = {};

  const todaySim = simulateSingleDay(rival, todayKey, 0, currentMinuteOfDay, nowDate);
  const todayMinutes = todaySim.minutesSoFar;
  const todaySessionsDone = todaySim.completedSessions;
  for (const [subj, mins] of Object.entries(todaySim.subjectMinutesSoFar)) {
    subjectTotals[subj] = (subjectTotals[subj] ?? 0) + mins;
  }

  let weekMinutes = 0;
  let overallMinutes = 0;
  let streak = todayMinutes >= 30 ? 1 : 0;
  let streakBroken = false;

  for (let daysAgo = 1; daysAgo <= 13; daysAgo++) {
    const dKey = dateKeyDaysAgo(daysAgo, nowDate);
    const pastSim = simulateSingleDay(rival, dKey, daysAgo, 24 * 60, nowDate);
    overallMinutes += pastSim.minutesSoFar;
    if (weekKeys.has(dKey)) {
      weekMinutes += pastSim.minutesSoFar;
    }
    if (!streakBroken) {
      if (pastSim.minutesSoFar >= 30) streak++;
      else streakBroken = true;
    }
  }
  weekMinutes += todayMinutes;
  overallMinutes += todayMinutes;

  const score = calculateFairScore(todayMinutes, todaySessionsDone, streak);

  return {
    rival,
    status: rival.paused ? 'INACTIVE' : todaySim.status,
    currentSubject: todaySim.currentSubject,
    currentBlockElapsedMin: todaySim.currentBlockElapsedMin,
    currentBlockTargetMin: todaySim.currentBlockTargetMin,
    todayStudiedMinutes: todayMinutes,
    weekStudiedMinutes: weekMinutes,
    overallStudiedMinutes: overallMinutes,
    todaySessionsCompleted: todaySessionsDone,
    streakDays: streak,
    scorePoints: score,
    subjectMinutes: subjectTotals
  };
}

export function buildReadingRoomParticipants(params: {
  profile: UserProfile;
  subjects: StudySubject[];
  topics: StudyTopic[];
  logs: StudyLog[];
  todayStudiedMinutes: number;
  weekStudiedMinutes: number;
  currentStreakDays: number;
  rivals: PseudoRivalProfile[];
  filter: ReadingRoomFilter;
  selectedSubjectFilter?: string;
  isUserFocusing?: boolean;
  activeFocusSubject?: string;
  activeFocusElapsedMin?: number;
  activeFocusTargetMin?: number;
  todayKey?: string;
  currentMinuteOfDay?: number;
}): ReadingRoomParticipant[] {
  const {
    profile,
    subjects,
    topics,
    logs,
    todayStudiedMinutes,
    weekStudiedMinutes,
    currentStreakDays,
    rivals,
    filter,
    selectedSubjectFilter = '',
    isUserFocusing = false,
    activeFocusSubject = '',
    activeFocusElapsedMin = 0,
    activeFocusTargetMin = 25,
    todayKey = todayDateKey(),
    currentMinuteOfDay = currentMinuteOfDayNow()
  } = params;

  const weekKeys = new Set(Object.values(currentWeekDateKeys()));
  const extra = isUserFocusing ? activeFocusElapsedMin : 0;

  let userPeriodMinutes = todayStudiedMinutes + extra;
  if (filter === 'THIS_WEEK') {
    userPeriodMinutes = weekStudiedMinutes + extra;
  } else if (filter === 'OVERALL') {
    const totalSec = logs.reduce((acc, l) => acc + effectiveLogSeconds(l), 0);
    userPeriodMinutes = Math.floor(totalSec / 60) + extra;
  } else if (filter === 'BY_SUBJECT') {
    const targetSub = selectedSubjectFilter.trim();
    if (targetSub) {
      const logged = Math.floor(
        logs
          .filter((l) => l.subjectName.toLowerCase() === targetSub.toLowerCase())
          .reduce((acc, l) => acc + effectiveLogSeconds(l), 0) / 60
      );
      const activeExtra =
        isUserFocusing && activeFocusSubject.toLowerCase() === targetSub.toLowerCase()
          ? activeFocusElapsedMin
          : 0;
      userPeriodMinutes = logged + activeExtra;
    }
  }

  const completedTopicsCount = topics.filter((t) => t.completed).length;
  const dayKeyTodayStr = dayKeyFromDateKey(todayKey);
  const todayCompletedTopics = topics.filter((t) => t.dayOfWeek === dayKeyTodayStr && t.completed).length;

  const userSessionsOrTopics =
    filter === 'TODAY'
      ? logs.filter((l) => l.dateKey === todayKey).length + todayCompletedTopics
      : filter === 'THIS_WEEK'
      ? logs.filter((l) => weekKeys.has(l.dateKey)).length + completedTopicsCount
      : logs.length + completedTopicsCount;

  const userScore = calculateFairScore(userPeriodMinutes, userSessionsOrTopics, currentStreakDays);
  const userStatus: PseudoRivalStatus = isUserFocusing
    ? 'STUDYING'
    : todayStudiedMinutes >= profile.dailyTargetMinutes
    ? 'SESSION_COMPLETED'
    : todayStudiedMinutes > 0
    ? 'ON_BREAK'
    : 'RESTING';

  const userParticipant: ReadingRoomParticipant = {
    id: 'current_user',
    displayName: profile.displayName || 'You',
    nickname: 'YOU',
    isCurrentUser: true,
    isPseudoRival: false,
    status: userStatus,
    activeSubject: isUserFocusing ? activeFocusSubject : subjects[0]?.name || 'Focused Study',
    sessionElapsedMin: isUserFocusing ? activeFocusElapsedMin : todayStudiedMinutes,
    sessionTargetMin: isUserFocusing ? activeFocusTargetMin : profile.dailyTargetMinutes,
    periodStudiedMinutes: userPeriodMinutes,
    streakDays: currentStreakDays,
    scorePoints: userScore,
    colorThemeIndex: 0,
    avatarStyle: 'CYBER_OWL',
    goalNote: profile.mainAcademicTarget,
    rank: 1
  };

  const rivalParticipants: ReadingRoomParticipant[] = rivals
    .filter((r) => !r.archived)
    .map((rival) => {
      const live = buildRivalLiveState(rival, todayKey, currentMinuteOfDay);
      let periodMin = live.todayStudiedMinutes;
      if (filter === 'THIS_WEEK') periodMin = live.weekStudiedMinutes;
      else if (filter === 'OVERALL') periodMin = live.overallStudiedMinutes;
      else if (filter === 'BY_SUBJECT') {
        const sub = selectedSubjectFilter.trim().toLowerCase();
        if (sub) {
          const entry = Object.entries(live.subjectMinutes).find(([k]) => k.toLowerCase() === sub);
          periodMin = entry ? entry[1] : 0;
        }
      }

      const periodScore = calculateFairScore(
        periodMin,
        filter === 'TODAY'
          ? live.todaySessionsCompleted
          : Math.max(periodMin > 0 ? 1 : 0, Math.floor(periodMin / 45)),
        live.streakDays
      );

      return {
        id: rival.id,
        displayName: rival.displayName || 'Study Peer',
        nickname: rival.nickname,
        isCurrentUser: false,
        isPseudoRival: true,
        status: live.status,
        activeSubject: live.currentSubject,
        sessionElapsedMin: live.currentBlockElapsedMin,
        sessionTargetMin: live.currentBlockTargetMin,
        periodStudiedMinutes: periodMin,
        streakDays: live.streakDays,
        scorePoints: periodScore,
        colorThemeIndex: rival.colorThemeIndex,
        avatarStyle: rival.avatarStyle,
        goalNote: rival.goalNote,
        rank: 0
      };
    });

  return [userParticipant, ...rivalParticipants]
    .sort((a, b) => {
      if (b.scorePoints !== a.scorePoints) return b.scorePoints - a.scorePoints;
      if (b.periodStudiedMinutes !== a.periodStudiedMinutes) {
        return b.periodStudiedMinutes - a.periodStudiedMinutes;
      }
      if (a.isCurrentUser !== b.isCurrentUser) return a.isCurrentUser ? -1 : 1;
      return 0;
    })
    .map((item, index) => ({ ...item, rank: index + 1 }));
}

export function starterSampleRivals(userId: string): PseudoRivalProfile[] {
  return [
    {
      id: 'starter_aarav',
      userId,
      displayName: 'Aarav (AI Sim)',
      nickname: 'Steady',
      avatarStyle: 'EMERALD_SCHOLAR',
      colorThemeIndex: 0,
      bio: 'Consistent morning physics & calculus sprints.',
      academicLevel: 'HSC',
      examYear: 2027,
      academicGroup: 'Science',
      subjectsCsv: 'Physics, Higher Math, Chemistry',
      strongSubjectsCsv: 'Physics',
      weakSubjectsCsv: 'Organic Chemistry',
      goalNote: 'BUET CSE Target',
      preset: 'THE_CONSISTENT_ONE',
      difficulty: 'COMPETITIVE',
      dailyTargetMinMin: 210,
      dailyTargetMaxMin: 300,
      weeklyTargetHours: 26,
      preferredStudyWindow: 'MORNING',
      sessionMinMinutes: 40,
      sessionMaxMinutes: 55,
      breakMinutes: 10,
      dailySessionsMin: 4,
      dailySessionsMax: 6,
      restDayKey: 'FRI',
      consistencyPercent: 85,
      variabilityPercent: 15,
      paused: false,
      archived: false,
      historyResetEpochMs: 0
    },
    {
      id: 'starter_nadia',
      userId,
      displayName: 'Nadia (AI Sim)',
      nickname: 'Deep Focus',
      avatarStyle: 'VIOLET_COSMOS',
      colorThemeIndex: 4,
      bio: 'Long afternoon biology & chemistry study sessions.',
      academicLevel: 'HSC',
      examYear: 2027,
      academicGroup: 'Science',
      subjectsCsv: 'Biology, Chemistry, Physics',
      strongSubjectsCsv: 'Biology',
      weakSubjectsCsv: 'Mechanics',
      goalNote: 'Dhaka Medical Target',
      preset: 'THE_DEEP_WORKER',
      difficulty: 'MODERATE',
      dailyTargetMinMin: 150,
      dailyTargetMaxMin: 240,
      weeklyTargetHours: 18,
      preferredStudyWindow: 'AFTERNOON',
      sessionMinMinutes: 55,
      sessionMaxMinutes: 80,
      breakMinutes: 15,
      dailySessionsMin: 2,
      dailySessionsMax: 4,
      restDayKey: 'SAT',
      consistencyPercent: 78,
      variabilityPercent: 20,
      paused: false,
      archived: false,
      historyResetEpochMs: 0
    },
    {
      id: 'starter_tanvir',
      userId,
      displayName: 'Tanvir (AI Sim)',
      nickname: 'Night Owl',
      avatarStyle: 'SKY_NAVIGATOR',
      colorThemeIndex: 1,
      bio: 'Evening problem sets, mixes light & burst days.',
      academicLevel: 'HSC',
      examYear: 2027,
      academicGroup: 'Science',
      subjectsCsv: 'Higher Math, ICT, Physics',
      strongSubjectsCsv: 'Higher Math',
      weakSubjectsCsv: 'Bangla',
      goalNote: 'DU KA Target',
      preset: 'THE_UNPREDICTABLE_COMPETITOR',
      difficulty: 'MODERATE',
      dailyTargetMinMin: 110,
      dailyTargetMaxMin: 250,
      weeklyTargetHours: 16,
      preferredStudyWindow: 'EVENING',
      sessionMinMinutes: 35,
      sessionMaxMinutes: 65,
      breakMinutes: 10,
      dailySessionsMin: 2,
      dailySessionsMax: 5,
      restDayKey: 'SUN',
      consistencyPercent: 68,
      variabilityPercent: 35,
      paused: false,
      archived: false,
      historyResetEpochMs: 0
    }
  ];
}
