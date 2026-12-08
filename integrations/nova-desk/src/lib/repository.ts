import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  increment,
  limit,
  onSnapshot,
  orderBy,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
  writeBatch,
  type Unsubscribe
} from 'firebase/firestore';
import {
  getAdoptedCompanionDeviceId,
  getOrCreateBrowserEcdsaIdentity
} from './companionBridge';
import { getFirebaseClients, getLocalDeviceId, getLocalDeviceName } from './firebase';
import {
  computeLeaseLiveElapsedSeconds,
  FOCUS_LEASE_TTL_MS,
  isLeaseConflict,
  isLeaseExpired,
  isLeaseTerminal
} from './focusLease';
import {
  computeGradeLabel,
  type AcademicRecord,
  type ActivityCategory,
  type ActivityEvent,
  type AppClassificationRule,
  type CalendarStudyEvent,
  type DayOfWeekKey,
  type DDayCountdown,
  type DevicePermissionStatus,
  type DevicePlatform,
  type DeviceRegistration,
  type FocusOutcome,
  type FocusSessionLease,
  type FocusSessionStatus,
  type MemoryCategory,
  type PairingInvite,
  type PersonalMemory,
  type PseudoRivalProfile,
  type SecurityAuditEvent,
  type StudyBookRecord,
  type StudyChallengeItem,
  type StudyLog,
  type StudySubject,
  type StudyTopic,
  type TodoItem,
  type TrustedDevice,
  type UserProfile,
  sortWakeAlarms,
  type WakeAlarmSummary
} from './models';
import { starterSampleRivals } from './pseudoRivalEngine';

const FOCUS_LEASE_DOC_ID = 'active';
const DESK_APP_VERSION = '1.0.0-desk';
const DEVICE_SCHEMA_VERSION = 2;

export interface TxDocSnap {
  exists: () => boolean;
  data: () => Record<string, unknown> | undefined;
}

export interface TxAdapter<Ref> {
  get: (ref: Ref) => Promise<TxDocSnap>;
  set: (ref: Ref, data: Record<string, unknown>, options?: { merge?: boolean }) => void;
  update: (ref: Ref, data: Record<string, unknown>) => void;
}

export function isNetworkOfflineError(err: unknown): boolean {
  const code = String((err as { code?: string })?.code ?? '').toLowerCase();
  const msg = String((err as { message?: string })?.message ?? '').toLowerCase();
  return (
    (typeof navigator !== 'undefined' && navigator.onLine === false) ||
    code === 'unavailable' ||
    msg.includes('offline') ||
    msg.includes('network')
  );
}

function asMillis(val: unknown): number {
  if (val instanceof Timestamp) return val.toMillis();
  if (typeof val === 'number') return val;
  if (val && typeof (val as { toMillis?: () => number }).toMillis === 'function') {
    return (val as { toMillis: () => number }).toMillis();
  }
  return 0;
}

function defaultProfile(userId: string, displayName: string): UserProfile {
  return {
    userId,
    displayName: displayName || 'Learner',
    companionName: 'NOVA',
    dailyTargetMinutes: 120,
    weeklyTargetHours: 14,
    nightlyCheckInHour: 20,
    nightlyCheckInMinute: 0,
    focusReminderEnabled: true,
    appBlockHookEnabled: false,
    activityMonitorHookEnabled: false,
    personalityIntensity: 'PLAYFUL',
    notificationIntensity: 'BALANCED',
    morningReminderHour: 8,
    quietHoursStartHour: 22,
    quietHoursEndHour: 7,
    weeklyReportEnabled: true,
    distractionAlertsEnabled: true,
    reducedMotionEnabled: false,
    aiDailyCallLimit: 20,
    country: 'Bangladesh',
    educationBoard: 'Dhaka',
    collegeName: '',
    academicLevel: 'HSC',
    academicGroup: 'Science',
    examYear: 2027,
    mainAcademicTarget: '',
    admissionGoal: '',
    collegeScheduleSummary: '',
    preferredLanguage: 'EN',
    accountabilityMode: 'STRICT',
    onboardingCompleted: false,
    novaSoundEnabled: true,
    xpPoints: 0
  };
}

function mapProfile(userId: string, d: Record<string, unknown> | undefined): UserProfile {
  const base = defaultProfile(userId, 'Learner');
  if (!d) return base;
  return {
    ...base,
    userId: String(d.userId ?? userId),
    displayName: String(d.displayName ?? base.displayName),
    companionName: String(d.companionName ?? 'NOVA'),
    dailyTargetMinutes: Number(d.dailyTargetMinutes ?? 120),
    weeklyTargetHours: Number(d.weeklyTargetHours ?? 14),
    nightlyCheckInHour: Number(d.nightlyCheckInHour ?? 20),
    nightlyCheckInMinute: Number(d.nightlyCheckInMinute ?? 0),
    focusReminderEnabled: Boolean(d.focusReminderEnabled ?? true),
    appBlockHookEnabled: Boolean(d.appBlockHookEnabled ?? false),
    activityMonitorHookEnabled: Boolean(d.activityMonitorHookEnabled ?? false),
    personalityIntensity: (d.personalityIntensity as UserProfile['personalityIntensity']) ?? 'PLAYFUL',
    notificationIntensity:
      (d.notificationIntensity as UserProfile['notificationIntensity']) ?? 'BALANCED',
    morningReminderHour: Number(d.morningReminderHour ?? 8),
    quietHoursStartHour: Number(d.quietHoursStartHour ?? 22),
    quietHoursEndHour: Number(d.quietHoursEndHour ?? 7),
    weeklyReportEnabled: Boolean(d.weeklyReportEnabled ?? true),
    distractionAlertsEnabled: Boolean(d.distractionAlertsEnabled ?? true),
    reducedMotionEnabled: Boolean(d.reducedMotionEnabled ?? false),
    aiDailyCallLimit: Number(d.aiDailyCallLimit ?? 20),
    country: String(d.country ?? 'Bangladesh'),
    educationBoard: String(d.educationBoard ?? 'Dhaka'),
    collegeName: String(d.collegeName ?? ''),
    academicLevel: String(d.academicLevel ?? 'HSC'),
    academicGroup: String(d.academicGroup ?? 'Science'),
    examYear: Number(d.examYear ?? 2027),
    mainAcademicTarget: String(d.mainAcademicTarget ?? ''),
    admissionGoal: String(d.admissionGoal ?? ''),
    collegeScheduleSummary: String(d.collegeScheduleSummary ?? ''),
    preferredLanguage: d.preferredLanguage === 'BN' ? 'BN' : 'EN',
    accountabilityMode:
      (d.accountabilityMode as UserProfile['accountabilityMode']) ?? 'STRICT',
    onboardingCompleted: Boolean(d.onboardingCompleted ?? false),
    novaSoundEnabled: Boolean(d.novaSoundEnabled ?? true),
    xpPoints: Number(d.xpPoints ?? 0)
  };
}

export async function ensureDeskUserAndDevice(userId: string, displayName: string): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) return;
  const { db } = clients;

  const userRef = doc(db, 'users', userId);
  const userSnap = await getDoc(userRef);
  if (!userSnap.exists()) {
    const cleanName = displayName.trim().slice(0, 60) || 'Learner';
    await setDoc(userRef, {
      ...defaultProfile(userId, cleanName),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  }

  const deviceId = getLocalDeviceId();
  const deviceRef = doc(db, 'users', userId, 'devices', deviceId);
  const devSnap = await getDoc(deviceRef);
  const nowMs = Date.now();
  if (devSnap.exists()) {
    const data = devSnap.data();
    if (Number(data.revokedAt ?? 0) > 0) {
      throw new Error('This NOVA Desk device was revoked. Remove revocation or sign out.');
    }
    const existingName = String(data.deviceName ?? '').trim();
    await updateDoc(deviceRef, {
      deviceName: existingName || getLocalDeviceName(),
      monitoringEnabled: false,
      shieldEnabled: false,
      monitoringPaused: false,
      permissionStatus: 'UNAVAILABLE' as DevicePermissionStatus,
      appVersion: DESK_APP_VERSION,
      deviceSchemaVersion: DEVICE_SCHEMA_VERSION,
      lastSeenAt: nowMs,
      lastSyncAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  } else {
    await setDoc(deviceRef, {
      userId,
      deviceId,
      platform: 'WEB_DESK' as DevicePlatform,
      deviceName: getLocalDeviceName(),
      monitoringEnabled: false,
      shieldEnabled: false,
      monitoringPaused: false,
      permissionStatus: 'UNAVAILABLE' as DevicePermissionStatus,
      appVersion: DESK_APP_VERSION,
      deviceSchemaVersion: DEVICE_SCHEMA_VERSION,
      lastSeenAt: nowMs,
      revokedAt: 0,
      lastSyncAt: serverTimestamp(),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  }
}

export interface EcosystemSubscriptions {
  onProfile: (p: UserProfile) => void;
  onSubjects: (s: StudySubject[]) => void;
  onTopics: (t: StudyTopic[]) => void;
  onLogs: (l: StudyLog[]) => void;
  onActivityEvents: (e: ActivityEvent[]) => void;
  onAppRules: (r: AppClassificationRule[]) => void;
  onDevices: (d: DeviceRegistration[]) => void;
  onFocusLease: (lease: FocusSessionLease | null) => void;
  onMemories: (m: PersonalMemory[]) => void;
  onAcademicRecords: (r: AcademicRecord[]) => void;
  onPseudoRivals: (r: PseudoRivalProfile[]) => void;
  onWakeAlarms: (alarms: WakeAlarmSummary[]) => void;
  onTodos?: (todos: TodoItem[]) => void;
  onCalendarEvents?: (events: CalendarStudyEvent[]) => void;
  onDDays?: (ddays: DDayCountdown[]) => void;
  onBooks?: (books: StudyBookRecord[]) => void;
  onChallenges?: (challenges: StudyChallengeItem[]) => void;
  onTrustedDevices?: (devices: TrustedDevice[]) => void;
  onPairingInvites?: (invites: PairingInvite[]) => void;
  onAuditLogs?: (logs: SecurityAuditEvent[]) => void;
  onError: (msg: string) => void;
}

export function subscribeUserEcosystem(userId: string, cb: EcosystemSubscriptions): () => void {
  const clients = getFirebaseClients();
  if (!clients) return () => undefined;
  const { db } = clients;
  const unsubs: Unsubscribe[] = [];

  const handleErr = (label: string) => (err: Error) => {
    cb.onError(`${label}: ${err.message}`);
  };

  unsubs.push(
    onSnapshot(
      doc(db, 'users', userId),
      (snap) => {
        cb.onProfile(mapProfile(userId, snap.exists() ? snap.data() : undefined));
      },
      handleErr('Profile sync')
    )
  );

  unsubs.push(
    onSnapshot(
      collection(db, 'users', userId, 'subjects'),
      (snap) => {
        const list: StudySubject[] = snap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            userId: String(x.userId ?? userId),
            name: String(x.name ?? ''),
            colorIndex: Number(x.colorIndex ?? 0),
            weeklyTargetHours: Number(x.weeklyTargetHours ?? 3),
            plannedDays: Array.isArray(x.plannedDays) ? (x.plannedDays as DayOfWeekKey[]) : []
          };
        });
        list.sort((a, b) => a.name.localeCompare(b.name));
        cb.onSubjects(list);
      },
      handleErr('Subjects sync')
    )
  );

  unsubs.push(
    onSnapshot(
      collection(db, 'users', userId, 'topics'),
      (snap) => {
        const list: StudyTopic[] = snap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            userId: String(x.userId ?? userId),
            subjectId: String(x.subjectId ?? ''),
            chapterTitle: String(x.chapterTitle ?? ''),
            topicTitle: String(x.topicTitle ?? ''),
            dayOfWeek: (x.dayOfWeek as DayOfWeekKey) ?? 'MON',
            estimatedMinutes: Number(x.estimatedMinutes ?? 30),
            completed: Boolean(x.completed ?? false)
          };
        });
        cb.onTopics(list);
      },
      handleErr('Topics sync')
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, 'users', userId, 'studyLogs'), orderBy('createdAt', 'desc'), limit(250)),
      (snap) => {
        const list: StudyLog[] = snap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            userId: String(x.userId ?? userId),
            subjectId: String(x.subjectId ?? ''),
            subjectName: String(x.subjectName ?? ''),
            topicTitle: String(x.topicTitle ?? ''),
            dateKey: String(x.dateKey ?? ''),
            studiedMinutes: Number(x.studiedMinutes ?? 0),
            distractionMinutes: Number(x.distractionMinutes ?? 0),
            focusOutcome: (x.focusOutcome as FocusOutcome) ?? 'COMPLETED',
            reflectionNote: String(x.reflectionNote ?? ''),
            durationSeconds: Number(x.durationSeconds ?? 0),
            source: (x.source as StudyLog['source']) ?? 'FOCUS_TIMER',
            status: (x.status as FocusSessionStatus) ?? 'COMPLETED',
            sessionId: String(x.sessionId ?? ''),
            deviceId: String(x.deviceId ?? ''),
            createdAtMs: asMillis(x.createdAt)
          };
        });
        cb.onLogs(list);
      },
      handleErr('Study logs sync')
    )
  );

  unsubs.push(
    onSnapshot(
      query(collection(db, 'users', userId, 'activityEvents'), orderBy('startedAt', 'desc'), limit(400)),
      (snap) => {
        const list: ActivityEvent[] = snap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            userId: String(x.userId ?? userId),
            deviceId: String(x.deviceId ?? ''),
            platform: (x.platform as DevicePlatform) ?? 'ANDROID',
            applicationIdentifier: String(x.applicationIdentifier ?? ''),
            domain: String(x.domain ?? ''),
            activityCategory: (x.activityCategory as ActivityCategory) ?? 'NEUTRAL',
            dateKey: String(x.dateKey ?? ''),
            startedAt: Number(x.startedAt ?? 0),
            endedAt: Number(x.endedAt ?? 0),
            durationSeconds: Number(x.durationSeconds ?? 0),
            eventSource: (x.eventSource as ActivityEvent['eventSource']) ?? 'ANDROID_USAGE',
            sessionId: String(x.sessionId ?? '')
          };
        });
        cb.onActivityEvents(list);
      },
      handleErr('Activity events sync')
    )
  );

  unsubs.push(
    onSnapshot(
      collection(db, 'users', userId, 'appRules'),
      (snap) => {
        const list: AppClassificationRule[] = snap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            userId: String(x.userId ?? userId),
            packageOrDomain: String(x.packageOrDomain ?? ''),
            displayLabel: String(x.displayLabel ?? ''),
            platform: (x.platform as DevicePlatform) ?? 'BROWSER',
            category: (x.category as ActivityCategory) ?? 'NEUTRAL',
            shieldBlocked: Boolean(x.shieldBlocked ?? false)
          };
        });
        list.sort((a, b) => a.displayLabel.localeCompare(b.displayLabel));
        cb.onAppRules(list);
      },
      handleErr('App rules sync')
    )
  );

  unsubs.push(
    onSnapshot(
      collection(db, 'users', userId, 'devices'),
      (snap) => {
        const list: DeviceRegistration[] = snap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            userId: String(x.userId ?? userId),
            deviceId: String(x.deviceId ?? d.id),
            platform: (x.platform as DevicePlatform) ?? 'ANDROID',
            deviceName: String(x.deviceName ?? 'Device'),
            monitoringEnabled: Boolean(x.monitoringEnabled ?? false),
            shieldEnabled: Boolean(x.shieldEnabled ?? false),
            monitoringPaused: Boolean(x.monitoringPaused ?? false),
            permissionStatus: (x.permissionStatus as DevicePermissionStatus) ?? 'UNAVAILABLE',
            appVersion: String(x.appVersion ?? '1.0.0'),
            deviceSchemaVersion: Number(x.deviceSchemaVersion ?? 1),
            lastSeenAt: Number(x.lastSeenAt ?? 0) || asMillis(x.lastSyncAt),
            revokedAt: Number(x.revokedAt ?? 0)
          };
        });
        list.sort((a, b) => {
          const aRev = a.revokedAt > 0 ? 1 : 0;
          const bRev = b.revokedAt > 0 ? 1 : 0;
          if (aRev !== bRev) return aRev - bRev;
          return b.lastSeenAt - a.lastSeenAt;
        });
        cb.onDevices(list);
      },
      handleErr('Devices sync')
    )
  );

  unsubs.push(
    onSnapshot(
      doc(db, 'users', userId, 'focusLeases', FOCUS_LEASE_DOC_ID),
      (snap) => {
        if (!snap.exists()) {
          cb.onFocusLease(null);
          return;
        }
        const x = snap.data();
        cb.onFocusLease({
          id: snap.id,
          userId: String(x.userId ?? userId),
          sessionId: String(x.sessionId ?? ''),
          subjectId: String(x.subjectId ?? ''),
          subjectName: String(x.subjectName ?? ''),
          topicTitle: String(x.topicTitle ?? ''),
          targetMinutes: Number(x.targetMinutes ?? 25),
          status: (x.status as FocusSessionStatus) ?? 'ACTIVE',
          source: (x.source as FocusSessionLease['source']) ?? 'FOCUS_TIMER',
          accumulatedSeconds: Number(x.accumulatedSeconds ?? 0),
          distractionMinutes: Number(x.distractionMinutes ?? 0),
          startedEpochMs: Number(x.startedEpochMs ?? 0),
          ownerDeviceId: String(x.ownerDeviceId ?? ''),
          ownerPlatform: (x.ownerPlatform as DevicePlatform) ?? 'ANDROID',
          ownerDeviceName: String(x.ownerDeviceName ?? ''),
          lastHeartbeatAt: Number(x.lastHeartbeatAt ?? 0),
          leaseExpiresAt: Number(x.leaseExpiresAt ?? 0),
          transferVersion: Number(x.transferVersion ?? 1)
        });
      },
      handleErr('Focus lease sync')
    )
  );

  unsubs.push(
    onSnapshot(
      collection(db, 'users', userId, 'memories'),
      (snap) => {
        const list: PersonalMemory[] = snap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            userId: String(x.userId ?? userId),
            category: (x.category as MemoryCategory) ?? 'ACADEMIC',
            title: String(x.title ?? ''),
            content: String(x.content ?? ''),
            source: (x.source as PersonalMemory['source']) ?? 'USER',
            confirmedByUser: Boolean(x.confirmedByUser ?? true),
            active: Boolean(x.active ?? true)
          };
        });
        cb.onMemories(list);
      },
      handleErr('Memories sync')
    )
  );

  unsubs.push(
    onSnapshot(
      collection(db, 'users', userId, 'academicRecords'),
      (snap) => {
        const list: AcademicRecord[] = snap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            userId: String(x.userId ?? userId),
            examTitle: String(x.examTitle ?? ''),
            subjectName: String(x.subjectName ?? ''),
            examDateKey: String(x.examDateKey ?? ''),
            marks: Number(x.marks ?? 0),
            maxMarks: Number(x.maxMarks ?? 100),
            grade: String(x.grade ?? ''),
            topicNotes: String(x.topicNotes ?? ''),
            source: (x.source as AcademicRecord['source']) ?? 'USER'
          };
        });
        list.sort((a, b) => b.examDateKey.localeCompare(a.examDateKey));
        cb.onAcademicRecords(list);
      },
      handleErr('Academic records sync')
    )
  );

  unsubs.push(
    onSnapshot(
      collection(db, 'users', userId, 'pseudoRivals'),
      (snap) => {
        const list: PseudoRivalProfile[] = snap.docs.map((d) => {
          const x = d.data();
          return {
            id: d.id,
            userId: String(x.userId ?? userId),
            displayName: String(x.displayName ?? ''),
            nickname: String(x.nickname ?? ''),
            avatarStyle: (x.avatarStyle as PseudoRivalProfile['avatarStyle']) ?? 'EMERALD_SCHOLAR',
            colorThemeIndex: Number(x.colorThemeIndex ?? 0),
            bio: String(x.bio ?? ''),
            academicLevel: String(x.academicLevel ?? 'HSC'),
            examYear: Number(x.examYear ?? 2027),
            academicGroup: String(x.academicGroup ?? 'Science'),
            subjectsCsv: String(x.subjectsCsv ?? 'Physics, Chemistry'),
            strongSubjectsCsv: String(x.strongSubjectsCsv ?? ''),
            weakSubjectsCsv: String(x.weakSubjectsCsv ?? ''),
            goalNote: String(x.goalNote ?? ''),
            preset: (x.preset as PseudoRivalProfile['preset']) ?? 'THE_BALANCED_SCHOLAR',
            difficulty: (x.difficulty as PseudoRivalProfile['difficulty']) ?? 'MODERATE',
            dailyTargetMinMin: Number(x.dailyTargetMinMin ?? 150),
            dailyTargetMaxMin: Number(x.dailyTargetMaxMin ?? 240),
            weeklyTargetHours: Number(x.weeklyTargetHours ?? 18),
            preferredStudyWindow:
              (x.preferredStudyWindow as PseudoRivalProfile['preferredStudyWindow']) ?? 'MIXED',
            sessionMinMinutes: Number(x.sessionMinMinutes ?? 35),
            sessionMaxMinutes: Number(x.sessionMaxMinutes ?? 55),
            breakMinutes: Number(x.breakMinutes ?? 10),
            dailySessionsMin: Number(x.dailySessionsMin ?? 3),
            dailySessionsMax: Number(x.dailySessionsMax ?? 5),
            restDayKey: (x.restDayKey as DayOfWeekKey) ?? 'FRI',
            consistencyPercent: Number(x.consistencyPercent ?? 76),
            variabilityPercent: Number(x.variabilityPercent ?? 20),
            paused: Boolean(x.paused ?? false),
            archived: Boolean(x.archived ?? false),
            historyResetEpochMs: Number(x.historyResetEpochMs ?? 0)
          };
        });
        cb.onPseudoRivals(list);
      },
      handleErr('Pseudo-rivals sync')
    )
  );

  unsubs.push(
    onSnapshot(
      collection(db, 'users', userId, 'wakeAlarms'),
      (snap) => {
        const list: WakeAlarmSummary[] = snap.docs.map((d) => {
          const x = d.data();
          return {
            alarmId: String(x.alarmId ?? d.id),
            enabled: Boolean(x.enabled ?? false),
            hour: Number(x.hour ?? 6),
            minute: Number(x.minute ?? 0),
            repeatDays: Array.isArray(x.repeatDays) ? (x.repeatDays as DayOfWeekKey[]) : [],
            label: String(x.label ?? 'Morning Study Routine'),
            style: String(x.style ?? 'MOTIVATING'),
            language: x.language === 'BN' ? 'BN' : 'EN',
            lightRoutineEnabled: Boolean(x.lightRoutineEnabled ?? true),
            lightThresholdLux: Number(x.lightThresholdLux ?? 75),
            lightRoutineMinutes: Number(x.lightRoutineMinutes ?? 25),
            alarmSoundName: String(x.alarmSoundName ?? 'Default Soft Chimes'),
            alarmVolumePercent: Number(x.alarmVolumePercent ?? 45),
            musicEnabled: Boolean(x.musicEnabled ?? true),
            musicTrack: String(x.musicTrack ?? 'SOFT_PIANO'),
            studyMusicName: String(x.studyMusicName ?? ''),
            musicVolumePercent: Number(x.musicVolumePercent ?? 28),
            primaryDeviceId: String(x.primaryDeviceId ?? ''),
            customMessage: String(x.customMessage ?? '')
          };
        });
        cb.onWakeAlarms(sortWakeAlarms(list));
      },
      () => cb.onWakeAlarms([])
    )
  );

  if (cb.onTodos) {
    unsubs.push(
      onSnapshot(
        query(collection(db, 'users', userId, 'todos'), orderBy('updatedAtMs', 'desc')),
        (snap) => {
          const list: TodoItem[] = snap.docs.map((d) => {
            const x = d.data();
            return {
              id: d.id,
              vaultId: String(x.vaultId ?? `vault_${userId}`),
              userId: String(x.userId ?? userId),
              subjectId: String(x.subjectId ?? ''),
              subjectName: String(x.subjectName ?? ''),
              title: String(x.title ?? ''),
              notes: String(x.notes ?? ''),
              dueDateKey: String(x.dueDateKey ?? ''),
              completed: Boolean(x.completed ?? false),
              completedAtMs: Number(x.completedAtMs ?? 0),
              priority: Number(x.priority ?? 1),
              sortOrder: Number(x.sortOrder ?? 0),
              updatedByDeviceId: String(x.updatedByDeviceId ?? ''),
              updatedAtMs: Number(x.updatedAtMs ?? 0)
            };
          });
          cb.onTodos?.(list);
        },
        () => cb.onTodos?.([])
      )
    );
  }

  if (cb.onCalendarEvents) {
    unsubs.push(
      onSnapshot(
        query(collection(db, 'users', userId, 'calendarEvents'), orderBy('dateKey', 'asc')),
        (snap) => {
          const list: CalendarStudyEvent[] = snap.docs.map((d) => {
            const x = d.data();
            return {
              id: d.id,
              vaultId: String(x.vaultId ?? `vault_${userId}`),
              userId: String(x.userId ?? userId),
              title: String(x.title ?? ''),
              subjectId: String(x.subjectId ?? ''),
              dateKey: String(x.dateKey ?? ''),
              startTimeMinutes: Number(x.startTimeMinutes ?? 540),
              durationMinutes: Number(x.durationMinutes ?? 60),
              eventType: (x.eventType as CalendarStudyEvent['eventType']) ?? 'STUDY_BLOCK',
              completed: Boolean(x.completed ?? false),
              updatedByDeviceId: String(x.updatedByDeviceId ?? ''),
              updatedAtMs: Number(x.updatedAtMs ?? 0)
            };
          });
          cb.onCalendarEvents?.(list);
        },
        () => cb.onCalendarEvents?.([])
      )
    );
  }

  if (cb.onDDays) {
    unsubs.push(
      onSnapshot(
        query(collection(db, 'users', userId, 'ddays'), orderBy('targetDateKey', 'asc')),
        (snap) => {
          const list: DDayCountdown[] = snap.docs.map((d) => {
            const x = d.data();
            return {
              id: d.id,
              vaultId: String(x.vaultId ?? `vault_${userId}`),
              userId: String(x.userId ?? userId),
              title: String(x.title ?? ''),
              targetDateKey: String(x.targetDateKey ?? ''),
              isPrimary: Boolean(x.isPrimary ?? false),
              colorIndex: Number(x.colorIndex ?? 2),
              updatedAtMs: Number(x.updatedAtMs ?? 0)
            };
          });
          cb.onDDays?.(list);
        },
        () => cb.onDDays?.([])
      )
    );
  }

  if (cb.onBooks) {
    unsubs.push(
      onSnapshot(
        query(collection(db, 'users', userId, 'books'), orderBy('updatedAtMs', 'desc')),
        (snap) => {
          const list: StudyBookRecord[] = snap.docs.map((d) => {
            const x = d.data();
            return {
              id: d.id,
              vaultId: String(x.vaultId ?? `vault_${userId}`),
              userId: String(x.userId ?? userId),
              title: String(x.title ?? ''),
              subjectId: String(x.subjectId ?? ''),
              subjectName: String(x.subjectName ?? ''),
              totalPages: Number(x.totalPages ?? 100),
              currentPage: Number(x.currentPage ?? 0),
              updatedAtMs: Number(x.updatedAtMs ?? 0)
            };
          });
          cb.onBooks?.(list);
        },
        () => cb.onBooks?.([])
      )
    );
  }

  if (cb.onChallenges) {
    unsubs.push(
      onSnapshot(
        query(collection(db, 'users', userId, 'challenges'), orderBy('updatedAtMs', 'desc')),
        (snap) => {
          const list: StudyChallengeItem[] = snap.docs.map((d) => {
            const x = d.data();
            return {
              id: d.id,
              vaultId: String(x.vaultId ?? `vault_${userId}`),
              userId: String(x.userId ?? userId),
              title: String(x.title ?? ''),
              category: String(x.category ?? 'STUDY_PLAN'),
              description: String(x.description ?? ''),
              targetValue: Number(x.targetValue ?? 7),
              currentProgress: Number(x.currentProgress ?? 0),
              unitLabel: String(x.unitLabel ?? 'days'),
              isOfficial: Boolean(x.isOfficial ?? true),
              joined: Boolean(x.joined ?? false),
              updatedAtMs: Number(x.updatedAtMs ?? 0)
            };
          });
          cb.onChallenges?.(list);
        },
        () => cb.onChallenges?.([])
      )
    );
  }

  const vaultId = `vault_${userId}`;
  if (cb.onTrustedDevices) {
    unsubs.push(
      onSnapshot(
        query(collection(db, 'ownerVaults', vaultId, 'trustedDevices'), orderBy('lastSeenAt', 'desc')),
        (snap) => {
          const list: TrustedDevice[] = snap.docs.map((d) => {
            const x = d.data();
            return {
              id: d.id,
              vaultId: String(x.vaultId ?? vaultId),
              deviceId: String(x.deviceId ?? d.id),
              physicalDeviceKey: String(x.physicalDeviceKey ?? d.id),
              platform: (x.platform as DevicePlatform) ?? 'WEB_DESK',
              deviceName: String(x.deviceName ?? ''),
              publicKeyBase64: String(x.publicKeyBase64 ?? ''),
              keyFingerprint: String(x.keyFingerprint ?? ''),
              pairingMethod: String(x.pairingMethod ?? ''),
              revokedAt: Number(x.revokedAt ?? 0),
              lastSeenAt: Number(x.lastSeenAt ?? 0),
              transportCapableLan: Boolean(x.transportCapableLan ?? false),
              lanHost: String(x.lanHost ?? ''),
              lanPort: Number(x.lanPort ?? 0),
              approvedByDeviceId: String(x.approvedByDeviceId ?? ''),
              appVersion: String(x.appVersion ?? '4.5.0')
            };
          });
          cb.onTrustedDevices?.(list);
        },
        () => cb.onTrustedDevices?.([])
      )
    );
  }

  if (cb.onPairingInvites) {
    unsubs.push(
      onSnapshot(
        query(collection(db, 'ownerVaults', vaultId, 'pairingInvites'), orderBy('expiresAtMs', 'desc'), limit(10)),
        (snap) => {
          const list: PairingInvite[] = snap.docs.map((d) => {
            const x = d.data();
            return {
              id: d.id,
              vaultId: String(x.vaultId ?? vaultId),
              inviteCode: String(x.inviteCode ?? d.id),
              creatorDeviceId: String(x.creatorDeviceId ?? ''),
              creatorDeviceName: String(x.creatorDeviceName ?? ''),
              creatorPublicKeyBase64: String(x.creatorPublicKeyBase64 ?? ''),
              challengeNonce: String(x.challengeNonce ?? ''),
              status: (x.status as PairingInvite['status']) ?? 'PENDING',
              expiresAtMs: Number(x.expiresAtMs ?? 0),
              claimedByDeviceId: String(x.claimedByDeviceId ?? ''),
              claimedByDeviceName: String(x.claimedByDeviceName ?? ''),
              claimedByPlatform: String(x.claimedByPlatform ?? ''),
              claimedPublicKeyBase64: String(x.claimedPublicKeyBase64 ?? ''),
              claimedSignatureBase64: String(x.claimedSignatureBase64 ?? ''),
              lanEndpoint: String(x.lanEndpoint ?? '')
            };
          });
          cb.onPairingInvites?.(list);
        },
        () => cb.onPairingInvites?.([])
      )
    );
  }

  if (cb.onAuditLogs) {
    unsubs.push(
      onSnapshot(
        query(collection(db, 'ownerVaults', vaultId, 'auditLogs'), orderBy('occurredAtMs', 'desc'), limit(25)),
        (snap) => {
          const list: SecurityAuditEvent[] = snap.docs.map((d) => {
            const x = d.data();
            return {
              id: d.id,
              vaultId: String(x.vaultId ?? vaultId),
              actorDeviceId: String(x.actorDeviceId ?? ''),
              targetDeviceId: String(x.targetDeviceId ?? ''),
              eventType: String(x.eventType ?? ''),
              summary: String(x.summary ?? ''),
              occurredAtMs: Number(x.occurredAtMs ?? 0)
            };
          });
          cb.onAuditLogs?.(list);
        },
        () => cb.onAuditLogs?.([])
      )
    );
  }

  return () => {
    unsubs.forEach((u) => u());
  };
}

// --- Focus Lease Transactions ---

export type DeskFocusLeaseResult =
  | { kind: 'ACQUIRED'; lease: FocusSessionLease }
  | { kind: 'CONFLICT'; activeLease: FocusSessionLease }
  | { kind: 'OFFLINE'; reason: string }
  | { kind: 'ERROR'; message: string };

export async function executeAcquireDeskFocusLeaseTx<Ref>(
  tx: TxAdapter<Ref>,
  leaseRef: Ref,
  params: {
    userId: string;
    sessionId: string;
    subjectId: string;
    subjectName: string;
    topicTitle: string;
    targetMinutes: number;
    startedEpochMs?: number;
  },
  ctx: {
    deviceId: string;
    deviceName: string;
    nowMs?: number;
    serverTs?: () => unknown;
  }
): Promise<DeskFocusLeaseResult> {
  const snap = await tx.get(leaseRef);
  const nowMs = ctx.nowMs ?? Date.now();
  const existing = snap.exists() ? (snap.data() as unknown as FocusSessionLease) : null;
  if (existing && isLeaseConflict(existing, ctx.deviceId, params.sessionId, nowMs)) {
    return { kind: 'CONFLICT', activeLease: existing };
  }
  const nextVersion = snap.exists() ? Math.max(1, Number(existing?.transferVersion ?? 1)) + 1 : 1;
  const expiresAt = nowMs + FOCUS_LEASE_TTL_MS;
  const tsFn = ctx.serverTs ?? serverTimestamp;
  const payload = {
    userId: params.userId,
    sessionId: params.sessionId.slice(0, 120),
    subjectId: (params.subjectId || 'general_focus').slice(0, 120),
    subjectName: (params.subjectName.trim() || 'Focused Study').slice(0, 80),
    topicTitle: params.topicTitle.trim().slice(0, 120),
    targetMinutes: Math.min(360, Math.max(1, Math.trunc(params.targetMinutes))),
    status: 'ACTIVE' as FocusSessionStatus,
    source: 'NOVA_DESK' as const,
    accumulatedSeconds: 0,
    distractionMinutes: 0,
    startedEpochMs: params.startedEpochMs ?? nowMs,
    ownerDeviceId: ctx.deviceId,
    ownerPlatform: 'WEB_DESK' as DevicePlatform,
    ownerDeviceName: ctx.deviceName,
    lastHeartbeatAt: nowMs,
    leaseExpiresAt: expiresAt,
    transferVersion: nextVersion,
    ...(snap.exists() ? {} : { createdAt: tsFn() }),
    updatedAt: tsFn()
  };
  tx.set(leaseRef, payload, { merge: snap.exists() });
  return {
    kind: 'ACQUIRED',
    lease: {
      ...payload,
      id: FOCUS_LEASE_DOC_ID
    }
  };
}

export async function acquireDeskFocusLease(params: {
  userId: string;
  sessionId: string;
  subjectId: string;
  subjectName: string;
  topicTitle: string;
  targetMinutes: number;
  startedEpochMs?: number;
}): Promise<DeskFocusLeaseResult> {
  const clients = getFirebaseClients();
  if (!clients) return { kind: 'OFFLINE', reason: 'Firebase not configured.' };
  const { db } = clients;
  const deviceId = getLocalDeviceId();
  const deviceName = getLocalDeviceName();
  const leaseRef = doc(db, 'users', params.userId, 'focusLeases', FOCUS_LEASE_DOC_ID);

  try {
    return await runTransaction(db, (tx) =>
      executeAcquireDeskFocusLeaseTx(tx as unknown as TxAdapter<typeof leaseRef>, leaseRef, params, {
        deviceId,
        deviceName
      })
    );
  } catch (err) {
    if (isNetworkOfflineError(err)) {
      return { kind: 'OFFLINE', reason: 'Network unavailable.' };
    }
    return { kind: 'ERROR', message: (err as Error).message || 'Could not start focus lease.' };
  }
}

export async function executeTransferFocusLeaseTx<Ref>(
  tx: TxAdapter<Ref>,
  leaseRef: Ref,
  params: {
    expectedSessionId: string;
    expectedVersion: number;
  },
  ctx: {
    deviceId: string;
    deviceName: string;
    nowMs?: number;
    serverTs?: () => unknown;
  }
): Promise<DeskFocusLeaseResult> {
  const snap = await tx.get(leaseRef);
  if (!snap.exists()) {
    return { kind: 'ERROR', message: 'No active focus session found to transfer.' };
  }
  const existing = { ...(snap.data() as unknown as FocusSessionLease), id: FOCUS_LEASE_DOC_ID };
  if (existing.sessionId !== params.expectedSessionId || isLeaseTerminal(existing)) {
    return { kind: 'ERROR', message: 'The active session has already ended.' };
  }
  if (existing.transferVersion !== params.expectedVersion) {
    return { kind: 'CONFLICT', activeLease: existing };
  }
  const nowMs = ctx.nowMs ?? Date.now();
  const tsFn = ctx.serverTs ?? serverTimestamp;
  const liveAccumulated = computeLeaseLiveElapsedSeconds(existing, nowMs);
  const nextVersion = existing.transferVersion + 1;
  const expiresAt = nowMs + FOCUS_LEASE_TTL_MS;

  tx.update(leaseRef, {
    ownerDeviceId: ctx.deviceId,
    ownerPlatform: 'WEB_DESK',
    ownerDeviceName: ctx.deviceName,
    accumulatedSeconds: liveAccumulated,
    lastHeartbeatAt: nowMs,
    leaseExpiresAt: expiresAt,
    transferVersion: nextVersion,
    updatedAt: tsFn()
  });

  return {
    kind: 'ACQUIRED',
    lease: {
      ...existing,
      ownerDeviceId: ctx.deviceId,
      ownerPlatform: 'WEB_DESK',
      ownerDeviceName: ctx.deviceName,
      accumulatedSeconds: liveAccumulated,
      lastHeartbeatAt: nowMs,
      leaseExpiresAt: expiresAt,
      transferVersion: nextVersion
    }
  };
}

export async function transferFocusLeaseToDesk(params: {
  userId: string;
  expectedSessionId: string;
  expectedVersion: number;
}): Promise<DeskFocusLeaseResult> {
  const clients = getFirebaseClients();
  if (!clients) return { kind: 'ERROR', message: 'Firebase not configured.' };
  const { db } = clients;
  const deviceId = getLocalDeviceId();
  const deviceName = getLocalDeviceName();
  const leaseRef = doc(db, 'users', params.userId, 'focusLeases', FOCUS_LEASE_DOC_ID);

  try {
    return await runTransaction(db, (tx) =>
      executeTransferFocusLeaseTx(tx as unknown as TxAdapter<typeof leaseRef>, leaseRef, params, {
        deviceId,
        deviceName
      })
    );
  } catch (err) {
    if (isNetworkOfflineError(err)) {
      return { kind: 'OFFLINE', reason: 'Offline — transfer requires network connection.' };
    }
    return { kind: 'ERROR', message: (err as Error).message || 'Transfer failed.' };
  }
}

export async function executeHeartbeatDeskFocusLeaseTx<Ref>(
  tx: TxAdapter<Ref>,
  leaseRef: Ref,
  params: {
    sessionId: string;
    status: 'ACTIVE' | 'PAUSED';
    accumulatedSeconds: number;
    distractionMinutes: number;
  },
  ctx: {
    deviceId: string;
    nowMs?: number;
    serverTs?: () => unknown;
  }
): Promise<boolean> {
  const snap = await tx.get(leaseRef);
  if (!snap.exists()) return false;
  const existing = snap.data() as unknown as FocusSessionLease;
  const nowMs = ctx.nowMs ?? Date.now();
  if (
    existing.sessionId !== params.sessionId ||
    existing.ownerDeviceId !== ctx.deviceId ||
    isLeaseTerminal(existing) ||
    isLeaseExpired(existing, nowMs)
  ) {
    return false;
  }
  const tsFn = ctx.serverTs ?? serverTimestamp;
  tx.update(leaseRef, {
    status: params.status,
    accumulatedSeconds: Math.min(43200, Math.max(0, Math.trunc(params.accumulatedSeconds))),
    distractionMinutes: Math.min(360, Math.max(0, Math.trunc(params.distractionMinutes))),
    lastHeartbeatAt: nowMs,
    leaseExpiresAt: nowMs + FOCUS_LEASE_TTL_MS,
    updatedAt: tsFn()
  });
  return true;
}

export async function heartbeatDeskFocusLease(params: {
  userId: string;
  sessionId: string;
  status: 'ACTIVE' | 'PAUSED';
  accumulatedSeconds: number;
  distractionMinutes: number;
}): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) return;
  const { db } = clients;
  const deviceId = getLocalDeviceId();
  const leaseRef = doc(db, 'users', params.userId, 'focusLeases', FOCUS_LEASE_DOC_ID);

  await runTransaction(db, async (tx) => {
    await executeHeartbeatDeskFocusLeaseTx(
      tx as unknown as TxAdapter<typeof leaseRef>,
      leaseRef,
      params,
      { deviceId }
    );
  });
}

export async function executeCompleteOrReleaseLeaseTx<Ref>(
  tx: TxAdapter<Ref>,
  refs: {
    leaseRef: Ref;
    logRef: Ref;
    userRef: Ref;
  },
  params: {
    userId: string;
    sessionId: string;
    subjectId: string;
    subjectName: string;
    topicTitle: string;
    dateKey: string;
    durationSeconds: number;
    distractionMinutes: number;
    finalStatus: FocusSessionStatus;
    focusOutcome: FocusOutcome;
    reflectionNote: string;
    awardXp?: boolean;
  },
  ctx: {
    deviceId: string;
    nowMs?: number;
    serverTs?: () => unknown;
    incrementFn?: (delta: number) => unknown;
  }
): Promise<{ logWritten: boolean; xpAwarded: number }> {
  // Phase 1: Execute ALL Firestore transaction reads BEFORE any writes.
  const leaseSnap = await tx.get(refs.leaseRef);
  const shouldWriteLog = params.finalStatus !== 'CANCELLED' && params.durationSeconds >= 5;
  const logSnap = shouldWriteLog ? await tx.get(refs.logRef) : null;

  // Phase 2: Execute writes only after all reads have completed.
  const nowMs = ctx.nowMs ?? Date.now();
  const tsFn = ctx.serverTs ?? serverTimestamp;
  const incFn = ctx.incrementFn ?? increment;

  if (leaseSnap.exists()) {
    const existing = leaseSnap.data() as unknown as FocusSessionLease;
    if (
      existing.sessionId === params.sessionId &&
      existing.ownerDeviceId === ctx.deviceId &&
      !isLeaseTerminal(existing)
    ) {
      tx.update(refs.leaseRef, {
        status: params.finalStatus,
        accumulatedSeconds: Math.min(43200, Math.max(0, Math.trunc(params.durationSeconds))),
        distractionMinutes: Math.min(360, Math.max(0, Math.trunc(params.distractionMinutes))),
        lastHeartbeatAt: nowMs,
        leaseExpiresAt: nowMs,
        updatedAt: tsFn()
      });
    }
  }

  if (shouldWriteLog && logSnap && !logSnap.exists()) {
    const mins = Math.min(720, Math.max(0, Math.round(params.durationSeconds / 60)));
    tx.set(refs.logRef, {
      userId: params.userId,
      subjectId: (params.subjectId || 'general_focus').slice(0, 120),
      subjectName: (params.subjectName.trim() || 'Focused Study').slice(0, 80),
      topicTitle: params.topicTitle.trim().slice(0, 120),
      dateKey: params.dateKey,
      studiedMinutes: mins,
      distractionMinutes: Math.min(360, Math.max(0, Math.trunc(params.distractionMinutes))),
      focusOutcome: params.focusOutcome,
      reflectionNote: params.reflectionNote.trim().slice(0, 300),
      durationSeconds: Math.min(43200, Math.max(0, Math.trunc(params.durationSeconds))),
      source: 'FOCUS_TIMER',
      status: params.finalStatus,
      sessionId: params.sessionId.slice(0, 120),
      deviceId: ctx.deviceId,
      createdAt: tsFn(),
      updatedAt: tsFn()
    });
    if (params.awardXp !== false && mins > 0) {
      const xpDelta = mins * 2 + (params.focusOutcome === 'COMPLETED' ? 15 : 0);
      tx.update(refs.userRef, {
        xpPoints: incFn(xpDelta),
        updatedAt: tsFn()
      });
      return { logWritten: true, xpAwarded: xpDelta };
    }
    return { logWritten: true, xpAwarded: 0 };
  }

  return { logWritten: false, xpAwarded: 0 };
}

export async function completeOrReleaseDeskFocusSession(params: {
  userId: string;
  sessionId: string;
  subjectId: string;
  subjectName: string;
  topicTitle: string;
  dateKey: string;
  durationSeconds: number;
  distractionMinutes: number;
  finalStatus: FocusSessionStatus;
  focusOutcome: FocusOutcome;
  reflectionNote: string;
  awardXp?: boolean;
}): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const { db } = clients;
  const deviceId = getLocalDeviceId();
  const leaseRef = doc(db, 'users', params.userId, 'focusLeases', FOCUS_LEASE_DOC_ID);
  const logRef = doc(db, 'users', params.userId, 'studyLogs', params.sessionId.slice(0, 120));
  const userRef = doc(db, 'users', params.userId);

  await runTransaction(db, async (tx) => {
    await executeCompleteOrReleaseLeaseTx(
      tx as unknown as TxAdapter<typeof leaseRef>,
      { leaseRef, logRef, userRef },
      params,
      { deviceId }
    );
  });
}

export async function recordManualStudyLog(params: {
  userId: string;
  subjectId: string;
  subjectName: string;
  topicTitle: string;
  dateKey: string;
  studiedMinutes: number;
  distractionMinutes: number;
  focusOutcome: FocusOutcome;
  reflectionNote: string;
}): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const { db } = clients;
  const logRef = doc(collection(db, 'users', params.userId, 'studyLogs'));
  const mins = Math.min(720, Math.max(1, Math.trunc(params.studiedMinutes)));
  await setDoc(logRef, {
    userId: params.userId,
    subjectId: (params.subjectId || 'general_focus').slice(0, 120),
    subjectName: (params.subjectName.trim() || 'Study Session').slice(0, 80),
    topicTitle: params.topicTitle.trim().slice(0, 120),
    dateKey: params.dateKey,
    studiedMinutes: mins,
    distractionMinutes: Math.min(360, Math.max(0, Math.trunc(params.distractionMinutes))),
    focusOutcome: params.focusOutcome,
    reflectionNote: params.reflectionNote.trim().slice(0, 300),
    durationSeconds: mins * 60,
    source: 'MANUAL',
    status: 'COMPLETED',
    sessionId: '',
    deviceId: getLocalDeviceId(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

// --- Planner CRUD ---

export async function addStudySubject(params: {
  userId: string;
  name: string;
  colorIndex: number;
  weeklyTargetHours: number;
  plannedDays: DayOfWeekKey[];
}): Promise<string> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const { db } = clients;
  const ref = doc(collection(db, 'users', params.userId, 'subjects'));
  await setDoc(ref, {
    userId: params.userId,
    name: params.name.trim().slice(0, 80),
    colorIndex: Math.min(5, Math.max(0, Math.trunc(params.colorIndex))),
    weeklyTargetHours: Math.min(60, Math.max(0.5, Number(params.weeklyTargetHours))),
    plannedDays: [...new Set(params.plannedDays)].slice(0, 7),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
  return ref.id;
}

export async function deleteStudySubjectAndTopics(
  userId: string,
  subjectId: string,
  topicIds: string[]
): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const { db } = clients;
  const batch = writeBatch(db);
  batch.delete(doc(db, 'users', userId, 'subjects', subjectId));
  for (const tid of topicIds) {
    batch.delete(doc(db, 'users', userId, 'topics', tid));
  }
  await batch.commit();
}

export async function addStudyTopic(params: {
  userId: string;
  subjectId: string;
  chapterTitle: string;
  topicTitle: string;
  dayOfWeek: DayOfWeekKey;
  estimatedMinutes: number;
}): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const { db } = clients;
  const ref = doc(collection(db, 'users', params.userId, 'topics'));
  await setDoc(ref, {
    userId: params.userId,
    subjectId: params.subjectId,
    chapterTitle: params.chapterTitle.trim().slice(0, 300),
    topicTitle: params.topicTitle.trim().slice(0, 500),
    dayOfWeek: params.dayOfWeek,
    estimatedMinutes: Math.min(480, Math.max(5, Math.trunc(params.estimatedMinutes))),
    completed: false,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function toggleTopicCompleted(
  userId: string,
  topicId: string,
  completed: boolean
): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  await updateDoc(doc(clients.db, 'users', userId, 'topics', topicId), {
    completed,
    updatedAt: serverTimestamp()
  });
}

export async function deleteStudyTopic(userId: string, topicId: string): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  await deleteDoc(doc(clients.db, 'users', userId, 'topics', topicId));
}

// --- Profile, Memories & Academic Records ---

export async function updateUserProfileFields(
  userId: string,
  patch: Partial<Omit<UserProfile, 'userId'>>
): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const payload: Record<string, unknown> = { ...patch, updatedAt: serverTimestamp() };
  if (typeof payload.displayName === 'string') {
    payload.displayName = payload.displayName.trim().slice(0, 60) || 'Learner';
  }
  if (typeof payload.companionName === 'string') {
    payload.companionName = payload.companionName.trim().slice(0, 30) || 'NOVA';
  }
  await updateDoc(doc(clients.db, 'users', userId), payload);
}

export async function savePersonalMemory(params: {
  userId: string;
  id?: string;
  category: MemoryCategory;
  title: string;
  content: string;
  confirmedByUser: boolean;
  active: boolean;
}): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const { db } = clients;
  if (params.id) {
    await updateDoc(doc(db, 'users', params.userId, 'memories', params.id), {
      category: params.category,
      title: params.title.trim().slice(0, 80),
      content: params.content.trim().slice(0, 400),
      confirmedByUser: params.confirmedByUser,
      active: params.active,
      updatedAt: serverTimestamp()
    });
  } else {
    const slug = `${params.category.toLowerCase()}_${params.title
      .trim()
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, '_')
      .slice(0, 48)}_${Date.now() % 10000}`.slice(0, 110);
    await setDoc(doc(db, 'users', params.userId, 'memories', slug), {
      userId: params.userId,
      category: params.category,
      title: params.title.trim().slice(0, 80),
      content: params.content.trim().slice(0, 400),
      source: 'USER',
      confirmedByUser: true,
      active: true,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  }
}

export async function deletePersonalMemory(userId: string, memoryId: string): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  await deleteDoc(doc(clients.db, 'users', userId, 'memories', memoryId));
}

export async function addAcademicRecord(params: {
  userId: string;
  examTitle: string;
  subjectName: string;
  examDateKey: string;
  marks: number;
  maxMarks: number;
  topicNotes: string;
}): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const ref = doc(collection(clients.db, 'users', params.userId, 'academicRecords'));
  const maxM = Math.min(10000, Math.max(1, Number(params.maxMarks)));
  const m = Math.min(maxM, Math.max(0, Number(params.marks)));
  await setDoc(ref, {
    userId: params.userId,
    examTitle: params.examTitle.trim().slice(0, 100),
    subjectName: params.subjectName.trim().slice(0, 80),
    examDateKey: params.examDateKey.trim(),
    marks: m,
    maxMarks: maxM,
    grade: computeGradeLabel(m, maxM),
    topicNotes: params.topicNotes.trim().slice(0, 300),
    source: 'USER',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp()
  });
}

export async function deleteAcademicRecord(userId: string, recordId: string): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  await deleteDoc(doc(clients.db, 'users', userId, 'academicRecords', recordId));
}

// --- Pseudo Rivals CRUD ---

export async function savePseudoRival(
  userId: string,
  rival: Omit<PseudoRivalProfile, 'userId'>
): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const { db } = clients;
  const docId = rival.id || `rival_${Date.now()}`;
  const ref = doc(db, 'users', userId, 'pseudoRivals', docId);
  const snap = await getDoc(ref);
  const fields = {
    displayName: rival.displayName.trim().slice(0, 60),
    nickname: rival.nickname.trim().slice(0, 30),
    avatarStyle: rival.avatarStyle,
    colorThemeIndex: Math.min(5, Math.max(0, Math.trunc(rival.colorThemeIndex))),
    bio: rival.bio.trim().slice(0, 240),
    academicLevel: rival.academicLevel.trim().slice(0, 40) || 'HSC',
    examYear: Math.min(2040, Math.max(2024, Math.trunc(rival.examYear))),
    academicGroup: rival.academicGroup.trim().slice(0, 40) || 'Science',
    subjectsCsv: rival.subjectsCsv.trim().slice(0, 240) || 'Physics, Chemistry',
    strongSubjectsCsv: rival.strongSubjectsCsv.trim().slice(0, 160),
    weakSubjectsCsv: rival.weakSubjectsCsv.trim().slice(0, 160),
    goalNote: rival.goalNote.trim().slice(0, 140),
    preset: rival.preset,
    difficulty: rival.difficulty,
    dailyTargetMinMin: Math.min(420, Math.max(30, Math.trunc(rival.dailyTargetMinMin))),
    dailyTargetMaxMin: Math.min(
      540,
      Math.max(Math.trunc(rival.dailyTargetMinMin), Math.trunc(rival.dailyTargetMaxMin))
    ),
    weeklyTargetHours: Math.min(56, Math.max(1, Math.trunc(rival.weeklyTargetHours))),
    preferredStudyWindow: rival.preferredStudyWindow,
    sessionMinMinutes: Math.min(90, Math.max(20, Math.trunc(rival.sessionMinMinutes))),
    sessionMaxMinutes: Math.min(
      95,
      Math.max(Math.trunc(rival.sessionMinMinutes), Math.trunc(rival.sessionMaxMinutes))
    ),
    breakMinutes: Math.min(20, Math.max(5, Math.trunc(rival.breakMinutes))),
    dailySessionsMin: Math.min(8, Math.max(1, Math.trunc(rival.dailySessionsMin))),
    dailySessionsMax: Math.min(
      10,
      Math.max(Math.trunc(rival.dailySessionsMin), Math.trunc(rival.dailySessionsMax))
    ),
    restDayKey: rival.restDayKey,
    consistencyPercent: Math.min(96, Math.max(20, Math.trunc(rival.consistencyPercent))),
    variabilityPercent: Math.min(45, Math.max(0, Math.trunc(rival.variabilityPercent))),
    paused: Boolean(rival.paused),
    archived: Boolean(rival.archived),
    historyResetEpochMs: Math.max(0, Math.trunc(rival.historyResetEpochMs))
  };
  if (snap.exists()) {
    await updateDoc(ref, { ...fields, updatedAt: serverTimestamp() });
  } else {
    await setDoc(ref, {
      userId,
      ...fields,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  }
}

export async function seedStarterPseudoRivals(userId: string): Promise<void> {
  const starters = starterSampleRivals(userId);
  for (const r of starters) {
    await savePseudoRival(userId, r);
  }
}

export async function deletePseudoRival(userId: string, rivalId: string): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  await deleteDoc(doc(clients.db, 'users', userId, 'pseudoRivals', rivalId));
}

// --- Devices & Cross-Platform Rules ---

export async function renameDeviceDoc(userId: string, deviceId: string, deviceName: string): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  await updateDoc(doc(clients.db, 'users', userId, 'devices', deviceId), {
    deviceName: deviceName.trim().slice(0, 80),
    updatedAt: serverTimestamp()
  });
}

export async function revokeDeviceDoc(userId: string, deviceId: string): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  await updateDoc(doc(clients.db, 'users', userId, 'devices', deviceId), {
    revokedAt: Date.now(),
    monitoringEnabled: false,
    shieldEnabled: false,
    monitoringPaused: true,
    updatedAt: serverTimestamp()
  });
}

export async function removeDeviceDoc(userId: string, deviceId: string): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  await deleteDoc(doc(clients.db, 'users', userId, 'devices', deviceId));
}

export async function upsertAppRuleDoc(params: {
  userId: string;
  packageOrDomain: string;
  displayLabel: string;
  platform: DevicePlatform;
  category: ActivityCategory;
  shieldBlocked: boolean;
}): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const { db } = clients;
  const cleanPkg = params.packageOrDomain.trim().toLowerCase().slice(0, 160);
  const ruleId = `${params.platform.toLowerCase()}_${cleanPkg.replace(/[^a-zA-Z0-9_.-]/g, '_')}`.slice(
    0,
    120
  );
  const ref = doc(db, 'users', params.userId, 'appRules', ruleId);
  const snap = await getDoc(ref);
  if (snap.exists()) {
    await updateDoc(ref, {
      displayLabel: (params.displayLabel.trim() || cleanPkg).slice(0, 80),
      category: params.category,
      shieldBlocked: params.shieldBlocked,
      updatedAt: serverTimestamp()
    });
  } else {
    await setDoc(ref, {
      userId: params.userId,
      packageOrDomain: cleanPkg,
      displayLabel: (params.displayLabel.trim() || cleanPkg).slice(0, 80),
      platform: params.platform,
      category: params.category,
      shieldBlocked: params.shieldBlocked,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  }
}

export async function deleteAppRuleDoc(userId: string, ruleId: string): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  await deleteDoc(doc(clients.db, 'users', userId, 'appRules', ruleId));
}

// --- Phase A/C Owner Vault, Pairing & Ecosystem Domain CRUD ---

export async function ensureDeskOwnerVaultRegistered(
  userId: string,
  displayName: string,
  lanHost = '',
  lanPort = 0
): Promise<string> {
  const clients = getFirebaseClients();
  if (!clients) return `vault_${userId}`;
  const { db } = clients;
  const vaultId = `vault_${userId}`;
  const deviceId = getLocalDeviceId();
  const deviceName = getLocalDeviceName();
  const hasCompanion = Boolean(getAdoptedCompanionDeviceId());
  const platform: DevicePlatform = hasCompanion ? 'WINDOWS' : 'WEB_DESK';

  const vaultRef = doc(db, 'ownerVaults', vaultId);
  const vaultSnap = await getDoc(vaultRef);
  if (!vaultSnap.exists()) {
    await setDoc(vaultRef, {
      vaultId,
      ownerUid: userId,
      memberUids: [userId],
      displayName: displayName || 'Learner',
      schemaVersion: 3,
      migratedFromUid: userId,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    });
  }

  let publicKeyBase64 = '';
  try {
    const ident = await getOrCreateBrowserEcdsaIdentity();
    publicKeyBase64 = ident.publicKeyBase64;
  } catch {
    publicKeyBase64 = 'desk-ecdsa-unavailable-fallback-public-key-placeholder';
  }

  const devRef = doc(db, 'ownerVaults', vaultId, 'trustedDevices', deviceId);
  await setDoc(
    devRef,
    {
      vaultId,
      deviceId,
      physicalDeviceKey: deviceId,
      platform,
      deviceName,
      publicKeyBase64,
      pairingMethod: hasCompanion ? 'WINDOWS_COMPANION_BRIDGE' : 'GOOGLE_WEB_DESK',
      revokedAt: 0,
      lastSeenAt: Date.now(),
      transportCapableLan: Boolean(lanHost && lanPort > 0),
      lanHost,
      lanPort,
      appVersion: DESK_APP_VERSION,
      updatedAt: serverTimestamp()
    },
    { merge: true }
  );
  return vaultId;
}

export async function claimPairingInviteFromDesk(codeOrQr: string): Promise<{ vaultId: string; code: string }> {
  const clients = getFirebaseClients();
  if (!clients || !clients.auth.currentUser) throw new Error('Sign in required.');
  const { db } = clients;
  const currentUid = clients.auth.currentUser.uid;
  let code = codeOrQr.trim().toUpperCase();
  if (codeOrQr.trim().startsWith('{')) {
    const parsed = JSON.parse(codeOrQr.trim()) as { code?: string };
    code = (parsed.code ?? '').trim().toUpperCase();
  }
  if (code.length < 6) throw new Error('Enter a valid 8-character pairing code or QR JSON.');

  const lookupSnap = await getDoc(doc(db, 'pairingLookup', code));
  if (!lookupSnap.exists()) throw new Error(`Pairing code ${code} not found.`);
  const data = lookupSnap.data();
  const vaultId = String(data.vaultId ?? '');
  const nonce = String(data.challengeNonce ?? '');
  const expiresAtMs = Number(data.expiresAtMs ?? 0);
  if (expiresAtMs > 0 && Date.now() > expiresAtMs) {
    throw new Error(`Pairing code ${code} has expired.`);
  }

  const deviceId = getLocalDeviceId();
  const deviceName = getLocalDeviceName();
  const ident = await getOrCreateBrowserEcdsaIdentity();
  const sigB64 = await ident.signProof(`${vaultId}|${code}|${nonce}|${deviceId}`);

  await updateDoc(doc(db, 'ownerVaults', vaultId, 'pairingInvites', code), {
    status: 'CLAIMED',
    claimedByUid: currentUid,
    claimedByDeviceId: deviceId,
    claimedByDeviceName: deviceName,
    claimedByPlatform: getAdoptedCompanionDeviceId() ? 'WINDOWS' : 'WEB_DESK',
    claimedPublicKeyBase64: ident.publicKeyBase64,
    claimedSignatureBase64: sigB64,
    updatedAt: serverTimestamp()
  });

  return { vaultId, code };
}

export async function approvePairingInviteFromDesk(
  vaultId: string,
  invite: PairingInvite
): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const { db } = clients;
  await setDoc(
    doc(db, 'ownerVaults', vaultId, 'trustedDevices', invite.claimedByDeviceId),
    {
      vaultId,
      deviceId: invite.claimedByDeviceId,
      physicalDeviceKey: invite.claimedByDeviceId,
      platform: (invite.claimedByPlatform as DevicePlatform) || 'ANDROID',
      deviceName: invite.claimedByDeviceName || 'Paired Device',
      publicKeyBase64: invite.claimedPublicKeyBase64,
      pairingMethod: 'QR_ECDSA_CHALLENGE',
      revokedAt: 0,
      lastSeenAt: Date.now(),
      approvedByDeviceId: getLocalDeviceId(),
      updatedAt: serverTimestamp()
    },
    { merge: true }
  );
  await updateDoc(doc(db, 'ownerVaults', vaultId, 'pairingInvites', invite.inviteCode), {
    status: 'APPROVED',
    updatedAt: serverTimestamp()
  });
}

export async function revokeVaultTrustedDevice(vaultId: string, targetDeviceId: string): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  await setDoc(
    doc(clients.db, 'ownerVaults', vaultId, 'trustedDevices', targetDeviceId),
    {
      revokedAt: Date.now(),
      updatedAt: serverTimestamp()
    },
    { merge: true }
  );
}

export async function upsertTodoDesk(
  userId: string,
  item: Partial<TodoItem> & { title: string }
): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const id = item.id || `todo_${Date.now()}_${Math.random().toString(16).slice(2, 6)}`;
  const completed = Boolean(item.completed);
  await setDoc(
    doc(clients.db, 'users', userId, 'todos', id),
    {
      userId,
      vaultId: `vault_${userId}`,
      subjectId: item.subjectId ?? '',
      subjectName: item.subjectName ?? '',
      title: item.title.trim().slice(0, 240),
      notes: (item.notes ?? '').trim().slice(0, 800),
      dueDateKey: item.dueDateKey ?? '',
      completed,
      completedAtMs: completed ? item.completedAtMs || Date.now() : 0,
      priority: item.priority ?? 1,
      sortOrder: item.sortOrder ?? 0,
      updatedByDeviceId: getLocalDeviceId(),
      updatedAtMs: Date.now(),
      updatedAt: serverTimestamp()
    },
    { merge: true }
  );
}

export async function deleteTodoDesk(userId: string, todoId: string): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  await deleteDoc(doc(clients.db, 'users', userId, 'todos', todoId));
}

export async function upsertCalendarEventDesk(
  userId: string,
  ev: Partial<CalendarStudyEvent> & { title: string; dateKey: string }
): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const id = ev.id || `cal_${Date.now()}_${Math.random().toString(16).slice(2, 6)}`;
  await setDoc(
    doc(clients.db, 'users', userId, 'calendarEvents', id),
    {
      userId,
      vaultId: `vault_${userId}`,
      title: ev.title.trim().slice(0, 200),
      subjectId: ev.subjectId ?? '',
      dateKey: ev.dateKey,
      startTimeMinutes: ev.startTimeMinutes ?? 540,
      durationMinutes: ev.durationMinutes ?? 60,
      eventType: ev.eventType ?? 'STUDY_BLOCK',
      completed: Boolean(ev.completed),
      updatedByDeviceId: getLocalDeviceId(),
      updatedAtMs: Date.now(),
      updatedAt: serverTimestamp()
    },
    { merge: true }
  );
}

export async function deleteCalendarEventDesk(userId: string, eventId: string): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  await deleteDoc(doc(clients.db, 'users', userId, 'calendarEvents', eventId));
}

export async function upsertDDayDesk(
  userId: string,
  item: Partial<DDayCountdown> & { title: string; targetDateKey: string }
): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const id = item.id || `dday_${Date.now()}_${Math.random().toString(16).slice(2, 6)}`;
  await setDoc(
    doc(clients.db, 'users', userId, 'ddays', id),
    {
      userId,
      vaultId: `vault_${userId}`,
      title: item.title.trim().slice(0, 120),
      targetDateKey: item.targetDateKey,
      isPrimary: Boolean(item.isPrimary),
      colorIndex: item.colorIndex ?? 2,
      updatedAtMs: Date.now(),
      updatedAt: serverTimestamp()
    },
    { merge: true }
  );
}

export async function deleteDDayDesk(userId: string, ddayId: string): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  await deleteDoc(doc(clients.db, 'users', userId, 'ddays', ddayId));
}

export async function upsertBookDesk(
  userId: string,
  book: Partial<StudyBookRecord> & { title: string }
): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const id = book.id || `book_${Date.now()}_${Math.random().toString(16).slice(2, 6)}`;
  const total = Math.max(1, Math.trunc(book.totalPages ?? 100));
  const cur = Math.min(total, Math.max(0, Math.trunc(book.currentPage ?? 0)));
  await setDoc(
    doc(clients.db, 'users', userId, 'books', id),
    {
      userId,
      vaultId: `vault_${userId}`,
      title: book.title.trim().slice(0, 160),
      subjectId: book.subjectId ?? '',
      subjectName: book.subjectName ?? '',
      totalPages: total,
      currentPage: cur,
      updatedAtMs: Date.now(),
      updatedAt: serverTimestamp()
    },
    { merge: true }
  );
}

export async function deleteBookDesk(userId: string, bookId: string): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  await deleteDoc(doc(clients.db, 'users', userId, 'books', bookId));
}

export async function upsertChallengeDesk(
  userId: string,
  item: Partial<StudyChallengeItem> & { title: string }
): Promise<void> {
  const clients = getFirebaseClients();
  if (!clients) throw new Error('Firebase not configured.');
  const id = item.id || `chal_${Date.now()}_${Math.random().toString(16).slice(2, 6)}`;
  await setDoc(
    doc(clients.db, 'users', userId, 'challenges', id),
    {
      userId,
      vaultId: `vault_${userId}`,
      title: item.title.trim().slice(0, 160),
      category: item.category ?? 'STUDY_PLAN',
      description: (item.description ?? '').trim().slice(0, 400),
      targetValue: Math.max(1, Math.trunc(item.targetValue ?? 7)),
      currentProgress: Math.max(0, Math.trunc(item.currentProgress ?? 0)),
      unitLabel: item.unitLabel ?? 'days',
      isOfficial: item.isOfficial ?? true,
      joined: Boolean(item.joined),
      updatedAtMs: Date.now(),
      updatedAt: serverTimestamp()
    },
    { merge: true }
  );
}
