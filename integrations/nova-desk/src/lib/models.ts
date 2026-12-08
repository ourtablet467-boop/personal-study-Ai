export type CompanionMood =
  | 'IDLE'
  | 'HAPPY'
  | 'CURIOUS'
  | 'THINKING'
  | 'STUDYING'
  | 'FOCUSED'
  | 'DISAPPOINTED'
  | 'SIDE_EYE'
  | 'FRUSTRATED'
  | 'SLEEPING'
  | 'CELEBRATING'
  | 'WORRIED'
  | 'MOTIVATING'
  | 'RECOVERING';

export type PersonalityIntensity = 'GENTLE' | 'PLAYFUL' | 'STRICT';
export type NotificationIntensity = 'LIGHT' | 'BALANCED' | 'FIRM';
export type AccountabilityMode = 'BALANCED' | 'STRICT' | 'VERY_STRICT';
export type AppLanguage = 'EN' | 'BN';

export type DayOfWeekKey = 'MON' | 'TUE' | 'WED' | 'THU' | 'FRI' | 'SAT' | 'SUN';
export const DAY_OF_WEEK_KEYS: DayOfWeekKey[] = ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'];
export const DAY_LABELS: Record<DayOfWeekKey, string> = {
  MON: 'Mon',
  TUE: 'Tue',
  WED: 'Wed',
  THU: 'Thu',
  FRI: 'Fri',
  SAT: 'Sat',
  SUN: 'Sun'
};

export type FocusSessionStatus = 'ACTIVE' | 'PAUSED' | 'COMPLETED' | 'INTERRUPTED' | 'CANCELLED';
export type FocusOutcome = 'COMPLETED' | 'INTERRUPTED' | 'SETBACK';

export type ActivityEventSource =
  | 'FOCUS_TIMER'
  | 'MANUAL'
  | 'ANDROID_USAGE'
  | 'WINDOWS_AGENT'
  | 'BROWSER_EXTENSION'
  | 'NOVA_DESK';

export type ActivityCategory = 'STUDY' | 'PRODUCTIVE' | 'NEUTRAL' | 'DISTRACTION' | 'BLOCKED';
export type DevicePlatform = 'ANDROID' | 'WINDOWS' | 'BROWSER' | 'WEB_DESK';
export type DevicePermissionStatus = 'GRANTED' | 'UNAVAILABLE' | 'DENIED';

export type MemoryCategory = 'ACADEMIC' | 'SCHEDULE' | 'GOAL' | 'PREFERENCE' | 'BEHAVIOR';
export type MemorySource = 'USER' | 'AI_INFERRED' | 'DOCUMENT' | 'SYSTEM';

export type RivalDifficulty = 'EASY' | 'MODERATE' | 'COMPETITIVE' | 'VERY_COMPETITIVE';
export type PseudoRivalPreset =
  | 'THE_CONSISTENT_ONE'
  | 'THE_DEEP_WORKER'
  | 'THE_SCIENCE_SPECIALIST'
  | 'THE_BALANCED_SCHOLAR'
  | 'THE_UNPREDICTABLE_COMPETITOR';
export type RivalStudyWindow = 'MORNING' | 'AFTERNOON' | 'EVENING' | 'LATE_NIGHT' | 'MIXED';
export type RivalAvatarStyle =
  | 'CYBER_OWL'
  | 'EMERALD_SCHOLAR'
  | 'SKY_NAVIGATOR'
  | 'AMBER_LANTERN'
  | 'VIOLET_COSMOS'
  | 'CORAL_SPRINTER';
export type PseudoRivalStatus = 'STUDYING' | 'ON_BREAK' | 'SESSION_COMPLETED' | 'RESTING' | 'INACTIVE';
export type ReadingRoomFilter = 'TODAY' | 'THIS_WEEK' | 'OVERALL' | 'BY_SUBJECT';

export interface LeaderboardTierInfo {
  id: 'IRON' | 'BRONZE' | 'SILVER' | 'GOLD' | 'DIAMOND' | 'PLATINUM' | 'INFINITY';
  title: string;
  minXp: number;
  badgeTag: string;
}

export const LEADERBOARD_TIERS: LeaderboardTierInfo[] = [
  { id: 'IRON', title: 'Iron', minXp: 0, badgeTag: 'Tier 1' },
  { id: 'BRONZE', title: 'Bronze', minXp: 250, badgeTag: 'Tier 2' },
  { id: 'SILVER', title: 'Silver', minXp: 750, badgeTag: 'Tier 3' },
  { id: 'GOLD', title: 'Gold', minXp: 1500, badgeTag: 'Tier 4' },
  { id: 'DIAMOND', title: 'Diamond', minXp: 3000, badgeTag: 'Tier 5' },
  { id: 'PLATINUM', title: 'Platinum', minXp: 5500, badgeTag: 'Tier 6' },
  { id: 'INFINITY', title: 'Infinity', minXp: 9000, badgeTag: 'Tier 7' }
];

export function tierForXp(xp: number): LeaderboardTierInfo {
  let matched = LEADERBOARD_TIERS[0];
  for (const tier of LEADERBOARD_TIERS) {
    if (xp >= tier.minXp) matched = tier;
  }
  return matched;
}

export function nextTierForXp(xp: number): LeaderboardTierInfo | null {
  return LEADERBOARD_TIERS.find((t) => t.minXp > xp) ?? null;
}

export const SUBJECT_COLORS = [
  '#22C55E', // Emerald
  '#38BDF8', // Sky
  '#F59E0B', // Amber
  '#F43F5E', // Rose
  '#A855F7', // Purple
  '#14B8A6'  // Teal
];

export interface UserProfile {
  userId: string;
  displayName: string;
  companionName: string;
  dailyTargetMinutes: number;
  weeklyTargetHours: number;
  nightlyCheckInHour: number;
  nightlyCheckInMinute: number;
  focusReminderEnabled: boolean;
  appBlockHookEnabled: boolean;
  activityMonitorHookEnabled: boolean;
  personalityIntensity: PersonalityIntensity;
  notificationIntensity: NotificationIntensity;
  morningReminderHour: number;
  quietHoursStartHour: number;
  quietHoursEndHour: number;
  weeklyReportEnabled: boolean;
  distractionAlertsEnabled: boolean;
  reducedMotionEnabled: boolean;
  aiDailyCallLimit: number;
  country: string;
  educationBoard: string;
  collegeName: string;
  academicLevel: string;
  academicGroup: string;
  examYear: number;
  mainAcademicTarget: string;
  admissionGoal: string;
  collegeScheduleSummary: string;
  preferredLanguage: AppLanguage;
  accountabilityMode: AccountabilityMode;
  onboardingCompleted: boolean;
  novaSoundEnabled: boolean;
  xpPoints: number;
}

export interface StudySubject {
  id: string;
  userId: string;
  name: string;
  colorIndex: number;
  weeklyTargetHours: number;
  plannedDays: DayOfWeekKey[];
}

export interface StudyTopic {
  id: string;
  userId: string;
  subjectId: string;
  chapterTitle: string;
  topicTitle: string;
  dayOfWeek: DayOfWeekKey;
  estimatedMinutes: number;
  completed: boolean;
}

export interface StudyLog {
  id: string;
  userId: string;
  subjectId: string;
  subjectName: string;
  topicTitle: string;
  dateKey: string;
  studiedMinutes: number;
  distractionMinutes: number;
  focusOutcome: FocusOutcome;
  reflectionNote: string;
  durationSeconds: number;
  source: ActivityEventSource;
  status: FocusSessionStatus;
  sessionId: string;
  deviceId: string;
  createdAtMs: number;
}

export interface ActivityEvent {
  id: string;
  userId: string;
  deviceId: string;
  platform: DevicePlatform;
  applicationIdentifier: string;
  domain: string;
  activityCategory: ActivityCategory;
  dateKey: string;
  startedAt: number;
  endedAt: number;
  durationSeconds: number;
  eventSource: ActivityEventSource;
  sessionId: string;
}

export interface DeviceRegistration {
  id: string;
  userId: string;
  deviceId: string;
  platform: DevicePlatform;
  deviceName: string;
  monitoringEnabled: boolean;
  shieldEnabled: boolean;
  monitoringPaused: boolean;
  permissionStatus: DevicePermissionStatus;
  appVersion: string;
  deviceSchemaVersion: number;
  lastSeenAt: number;
  revokedAt: number;
}

export interface FocusSessionLease {
  id: string;
  userId: string;
  sessionId: string;
  subjectId: string;
  subjectName: string;
  topicTitle: string;
  targetMinutes: number;
  status: FocusSessionStatus;
  source: ActivityEventSource;
  accumulatedSeconds: number;
  distractionMinutes: number;
  startedEpochMs: number;
  ownerDeviceId: string;
  ownerPlatform: DevicePlatform;
  ownerDeviceName: string;
  lastHeartbeatAt: number;
  leaseExpiresAt: number;
  transferVersion: number;
}

export interface AppClassificationRule {
  id: string;
  userId: string;
  packageOrDomain: string;
  displayLabel: string;
  platform: DevicePlatform;
  category: ActivityCategory;
  shieldBlocked: boolean;
}

export interface PersonalMemory {
  id: string;
  userId: string;
  category: MemoryCategory;
  title: string;
  content: string;
  source: MemorySource;
  confirmedByUser: boolean;
  active: boolean;
}

export interface AcademicRecord {
  id: string;
  userId: string;
  examTitle: string;
  subjectName: string;
  examDateKey: string;
  marks: number;
  maxMarks: number;
  grade: string;
  topicNotes: string;
  source: MemorySource;
}

export interface PseudoRivalProfile {
  id: string;
  userId: string;
  displayName: string;
  nickname: string;
  avatarStyle: RivalAvatarStyle;
  colorThemeIndex: number;
  bio: string;
  academicLevel: string;
  examYear: number;
  academicGroup: string;
  subjectsCsv: string;
  strongSubjectsCsv: string;
  weakSubjectsCsv: string;
  goalNote: string;
  preset: PseudoRivalPreset;
  difficulty: RivalDifficulty;
  dailyTargetMinMin: number;
  dailyTargetMaxMin: number;
  weeklyTargetHours: number;
  preferredStudyWindow: RivalStudyWindow;
  sessionMinMinutes: number;
  sessionMaxMinutes: number;
  breakMinutes: number;
  dailySessionsMin: number;
  dailySessionsMax: number;
  restDayKey: DayOfWeekKey;
  consistencyPercent: number;
  variabilityPercent: number;
  paused: boolean;
  archived: boolean;
  historyResetEpochMs: number;
}

export interface WakeAlarmSummary {
  alarmId: string;
  enabled: boolean;
  hour: number;
  minute: number;
  repeatDays: DayOfWeekKey[];
  label: string;
  style: string;
  language: AppLanguage;
  lightRoutineEnabled: boolean;
  lightThresholdLux: number;
  lightRoutineMinutes: number;
  alarmSoundName: string;
  alarmVolumePercent: number;
  musicEnabled: boolean;
  musicTrack: string;
  studyMusicName: string;
  musicVolumePercent: number;
  primaryDeviceId: string;
  customMessage: string;
}

export function sortWakeAlarms(list: WakeAlarmSummary[]): WakeAlarmSummary[] {
  return [...list].sort((a, b) => {
    if (a.enabled !== b.enabled) return a.enabled ? -1 : 1;
    if (a.hour !== b.hour) return a.hour - b.hour;
    if (a.minute !== b.minute) return a.minute - b.minute;
    return a.alarmId.localeCompare(b.alarmId);
  });
}

export interface OfflinePendingFocusRecord {
  userId: string;
  sessionId: string;
  subjectId: string;
  subjectName: string;
  topicTitle: string;
  dateKey: string;
  startedEpochMs: number;
  endedEpochMs: number;
  durationSeconds: number;
  targetMinutes: number;
  distractionMinutes: number;
  reflectionNote: string;
  deviceId: string;
}

export function computeGradeLabel(marks: number, maxMarks: number): string {
  if (maxMarks <= 0) return 'N/A';
  const pct = (marks / maxMarks) * 100;
  if (pct >= 80) return 'A+';
  if (pct >= 70) return 'A';
  if (pct >= 60) return 'A-';
  if (pct >= 50) return 'B';
  if (pct >= 40) return 'C';
  if (pct >= 33) return 'D';
  return 'F';
}

export function computeProfileCompleteness(
  profile: UserProfile,
  memories: PersonalMemory[],
  records: AcademicRecord[],
  subjects: StudySubject[]
): number {
  let score = 0;
  if (profile.displayName.trim() && profile.displayName.trim() !== 'Learner') score += 15;
  if (profile.collegeName.trim()) score += 15;
  if (profile.mainAcademicTarget.trim()) score += 15;
  if (profile.admissionGoal.trim()) score += 15;
  if (profile.collegeScheduleSummary.trim()) score += 10;
  if (memories.some((m) => m.confirmedByUser && m.active)) score += 10;
  if (subjects.length > 0) score += 10;
  if (records.length > 0) score += 10;
  return Math.min(100, Math.max(0, score));
}

export type TransportMode =
  | 'DIRECT_LAN'
  | 'DIRECT_REMOTE_PEER'
  | 'SECURE_RELAY'
  | 'RECONNECTING'
  | 'OFFLINE';

export interface TrustedDevice {
  id: string;
  vaultId: string;
  deviceId: string;
  physicalDeviceKey: string;
  platform: DevicePlatform;
  deviceName: string;
  publicKeyBase64: string;
  keyFingerprint: string;
  pairingMethod: string;
  revokedAt: number;
  lastSeenAt: number;
  transportCapableLan: boolean;
  lanHost: string;
  lanPort: number;
  approvedByDeviceId: string;
  appVersion: string;
}

export interface PairingInvite {
  id: string;
  vaultId: string;
  inviteCode: string;
  creatorDeviceId: string;
  creatorDeviceName: string;
  creatorPublicKeyBase64: string;
  challengeNonce: string;
  status: 'PENDING' | 'CLAIMED' | 'APPROVED' | 'CONSUMED' | 'EXPIRED' | 'REJECTED';
  expiresAtMs: number;
  claimedByDeviceId: string;
  claimedByDeviceName: string;
  claimedByPlatform: string;
  claimedPublicKeyBase64: string;
  claimedSignatureBase64: string;
  lanEndpoint: string;
}

export interface SecurityAuditEvent {
  id: string;
  vaultId: string;
  actorDeviceId: string;
  targetDeviceId: string;
  eventType: string;
  summary: string;
  occurredAtMs: number;
}

export interface TodoItem {
  id: string;
  vaultId: string;
  userId: string;
  subjectId: string;
  subjectName: string;
  title: string;
  notes: string;
  dueDateKey: string;
  completed: boolean;
  completedAtMs: number;
  priority: number;
  sortOrder: number;
  updatedByDeviceId: string;
  updatedAtMs: number;
}

export interface CalendarStudyEvent {
  id: string;
  vaultId: string;
  userId: string;
  title: string;
  subjectId: string;
  dateKey: string;
  startTimeMinutes: number;
  durationMinutes: number;
  eventType: 'STUDY_BLOCK' | 'EXAM' | 'DEADLINE' | 'REMINDER';
  completed: boolean;
  updatedByDeviceId: string;
  updatedAtMs: number;
}

export interface DDayCountdown {
  id: string;
  vaultId: string;
  userId: string;
  title: string;
  targetDateKey: string;
  isPrimary: boolean;
  colorIndex: number;
  updatedAtMs: number;
}

export interface StudyBookRecord {
  id: string;
  vaultId: string;
  userId: string;
  title: string;
  subjectId: string;
  subjectName: string;
  totalPages: number;
  currentPage: number;
  updatedAtMs: number;
}

export interface StudyChallengeItem {
  id: string;
  vaultId: string;
  userId: string;
  title: string;
  category: string;
  description: string;
  targetValue: number;
  currentProgress: number;
  unitLabel: string;
  isOfficial: boolean;
  joined: boolean;
  updatedAtMs: number;
}
