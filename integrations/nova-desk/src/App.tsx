import { useCallback, useEffect, useRef, useState } from 'react';
import { onAuthStateChanged, type User } from 'firebase/auth';
import { AuthGateScreen } from './components/AuthGateScreen';
import { LayoutShell, type DeskTab } from './components/LayoutShell';
import { buildProgressAnalytics } from './lib/analytics';
import {
  getBridgeToken,
  probeCompanionHealth,
  setBridgeToken as persistBridgeTokenSession,
  type CompanionHealthInfo
} from './lib/companionBridge';
import { todayDateKey } from './lib/dateUtils';
import {
  getFirebaseClients,
  getLocalDeviceId,
  isFirebaseConfigured,
  signInWithGoogleDesk,
  signOutAndPurgeLocalData
} from './lib/firebase';
import {
  clearOfflineQueue,
  detectOfflineOverlap,
  enqueueOfflineFocusRecord,
  FOCUS_HEARTBEAT_INTERVAL_MS,
  isLeaseTerminal,
  loadActiveFocusBackup,
  loadOfflineQueue,
  removeOfflineFocusRecord,
  saveActiveFocusBackup,
  type OfflineOverlapResult
} from './lib/focusLease';
import type {
  AcademicRecord,
  ActivityEvent,
  AppClassificationRule,
  CalendarStudyEvent,
  CompanionMood,
  DDayCountdown,
  DeviceRegistration,
  FocusSessionLease,
  OfflinePendingFocusRecord,
  PairingInvite,
  PersonalMemory,
  PseudoRivalProfile,
  SecurityAuditEvent,
  StudyBookRecord,
  StudyChallengeItem,
  StudyLog,
  StudySubject,
  StudyTopic,
  TodoItem,
  TrustedDevice,
  UserProfile,
  WakeAlarmSummary
} from './lib/models';
import {
  acquireDeskFocusLease,
  addAcademicRecord,
  addStudySubject,
  addStudyTopic,
  approvePairingInviteFromDesk,
  claimPairingInviteFromDesk,
  completeOrReleaseDeskFocusSession,
  deleteAcademicRecord,
  deleteAppRuleDoc,
  deleteBookDesk,
  deleteCalendarEventDesk,
  deleteDDayDesk,
  deletePersonalMemory,
  deletePseudoRival,
  deleteStudySubjectAndTopics,
  deleteStudyTopic,
  deleteTodoDesk,
  ensureDeskOwnerVaultRegistered,
  ensureDeskUserAndDevice,
  heartbeatDeskFocusLease,
  isNetworkOfflineError,
  recordManualStudyLog,
  removeDeviceDoc,
  renameDeviceDoc,
  revokeDeviceDoc,
  revokeVaultTrustedDevice,
  savePersonalMemory,
  savePseudoRival,
  seedStarterPseudoRivals,
  subscribeUserEcosystem,
  toggleTopicCompleted,
  transferFocusLeaseToDesk,
  updateUserProfileFields,
  upsertAppRuleDoc,
  upsertBookDesk,
  upsertCalendarEventDesk,
  upsertChallengeDesk,
  upsertDDayDesk,
  upsertTodoDesk
} from './lib/repository';
import { BattlePage } from './pages/BattlePage';
import { CalendarPage } from './pages/CalendarPage';
import { DevicesPage } from './pages/DevicesPage';
import { FocusPage, type ActiveLocalFocusState } from './pages/FocusPage';
import { HomePage } from './pages/HomePage';
import { PlannerPage } from './pages/PlannerPage';
import { ProfilePage } from './pages/ProfilePage';
import { SettingsPage } from './pages/SettingsPage';
import { StatisticsPage } from './pages/StatisticsPage';
import { TodoPage } from './pages/TodoPage';

function playCompletionChime() {
  try {
    const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
    if (!AudioCtx) return;
    const ctx = new AudioCtx();
    const now = ctx.currentTime;
    [523.25, 659.25].forEach((freq, i) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'sine';
      osc.frequency.value = freq;
      gain.gain.setValueAtTime(0.06, now + i * 0.18);
      gain.gain.exponentialRampToValueAtTime(0.001, now + i * 0.18 + 0.45);
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start(now + i * 0.18);
      osc.stop(now + i * 0.18 + 0.5);
    });
  } catch {
    // ignore audio restrictions
  }
}

export function App() {
  const configured = isFirebaseConfigured();
  const [localDeviceId, setLocalDeviceId] = useState<string>(() => getLocalDeviceId());
  const [user, setUser] = useState<User | null>(null);
  const [authReady, setAuthReady] = useState(!configured);
  const [signingIn, setSigningIn] = useState(false);
  const [authError, setAuthError] = useState<string | null>(null);
  const [activeTab, setActiveTab] = useState<DeskTab>('home');
  const [isOnline, setIsOnline] = useState(
    typeof navigator !== 'undefined' ? navigator.onLine : true
  );

  // Companion Bridge & Owner Vault state
  const [companionHealth, setCompanionHealth] = useState<CompanionHealthInfo | null>(null);
  const [bridgeToken, setBridgeTokenState] = useState<string>(() => getBridgeToken());
  const [vaultId, setVaultId] = useState<string>('');
  const [trustedDevices, setTrustedDevices] = useState<TrustedDevice[]>([]);
  const [pairingInvites, setPairingInvites] = useState<PairingInvite[]>([]);
  const [auditLogs, setAuditLogs] = useState<SecurityAuditEvent[]>([]);

  // Cloud state
  const [profile, setProfile] = useState<UserProfile>({
    userId: '',
    displayName: 'Learner',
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
  });
  const [subjects, setSubjects] = useState<StudySubject[]>([]);
  const [topics, setTopics] = useState<StudyTopic[]>([]);
  const [logs, setLogs] = useState<StudyLog[]>([]);
  const [activityEvents, setActivityEvents] = useState<ActivityEvent[]>([]);
  const [appRules, setAppRules] = useState<AppClassificationRule[]>([]);
  const [devices, setDevices] = useState<DeviceRegistration[]>([]);
  const [activeLease, setActiveLease] = useState<FocusSessionLease | null>(null);
  const [memories, setMemories] = useState<PersonalMemory[]>([]);
  const [academicRecords, setAcademicRecords] = useState<AcademicRecord[]>([]);
  const [pseudoRivals, setPseudoRivals] = useState<PseudoRivalProfile[]>([]);
  const [wakeAlarms, setWakeAlarms] = useState<WakeAlarmSummary[]>([]);
  const [todos, setTodos] = useState<TodoItem[]>([]);
  const [calendarEvents, setCalendarEvents] = useState<CalendarStudyEvent[]>([]);
  const [ddays, setDDays] = useState<DDayCountdown[]>([]);
  const [books, setBooks] = useState<StudyBookRecord[]>([]);
  const [challenges, setChallenges] = useState<StudyChallengeItem[]>([]);

  // Local Focus & Offline state
  const [localFocus, setLocalFocus] = useState<ActiveLocalFocusState | null>(null);
  const [startedEpochMs, setStartedEpochMs] = useState<number>(0);
  const [conflictNotice, setConflictNotice] = useState<FocusSessionLease | null>(null);
  const [focusBanner, setFocusBanner] = useState<string | null>(null);
  const [offlineQueue, setOfflineQueue] = useState<OfflinePendingFocusRecord[]>([]);
  const [pendingOverlap, setPendingOverlap] = useState<{
    record: OfflinePendingFocusRecord;
    overlap: OfflineOverlapResult;
  } | null>(null);

  const chimePlayedRef = useRef<string | null>(null);

  const handleSaveBridgeToken = useCallback((token: string) => {
    persistBridgeTokenSession(token);
    setBridgeTokenState(token.trim());
  }, []);

  // Probe local HP EliteBook G6 Windows Companion HTTP bridge (127.0.0.1:47831)
  useEffect(() => {
    let active = true;
    const probe = async () => {
      const info = await probeCompanionHealth();
      if (!active) return;
      setCompanionHealth(info);
      if (info?.deviceId) {
        setLocalDeviceId(getLocalDeviceId());
      }
    };
    void probe();
    const interval = window.setInterval(() => void probe(), 60_000);
    return () => {
      active = false;
      window.clearInterval(interval);
    };
  }, []);

  useEffect(() => {
    const onOnline = () => setIsOnline(true);
    const onOffline = () => setIsOnline(false);
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, []);

  useEffect(() => {
    const clients = getFirebaseClients();
    if (!clients) {
      setAuthReady(true);
      return;
    }
    return onAuthStateChanged(clients.auth, (u) => {
      setUser(u);
      setAuthReady(true);
    });
  }, []);

  // Subscribe to Firestore + restore backup
  useEffect(() => {
    if (!user) {
      setOfflineQueue([]);
      setLocalFocus(null);
      setConflictNotice(null);
      setPendingOverlap(null);
      setSubjects([]);
      setTopics([]);
      setLogs([]);
      setActivityEvents([]);
      setDevices([]);
      setActiveLease(null);
      setWakeAlarms([]);
      setTodos([]);
      setCalendarEvents([]);
      setDDays([]);
      setBooks([]);
      setChallenges([]);
      setTrustedDevices([]);
      setPairingInvites([]);
      setAuditLogs([]);
      setVaultId('');
      return;
    }
    setOfflineQueue(loadOfflineQueue(user.uid));

    const backup = loadActiveFocusBackup(user.uid);
    if (backup) {
      const catchUp =
        backup.status === 'ACTIVE'
          ? Math.max(0, Math.floor((Date.now() - backup.lastTickMs) / 1000))
          : 0;
      setLocalFocus({
        sessionId: backup.sessionId,
        subjectId: backup.subjectId,
        subjectName: backup.subjectName,
        topicTitle: backup.topicTitle,
        targetMinutes: backup.targetMinutes,
        status: backup.status,
        elapsedSeconds: backup.accumulatedSeconds + catchUp,
        distractionMinutes: backup.distractionMinutes,
        offlineOnly: backup.offlineOnly
      });
      setStartedEpochMs(backup.startedEpochMs);
    }

    ensureDeskUserAndDevice(user.uid, user.displayName || 'Learner').catch((e) =>
      setAuthError((e as Error).message)
    );
    ensureDeskOwnerVaultRegistered(
      user.uid,
      user.displayName || 'Learner',
      companionHealth?.lanHost ?? '',
      companionHealth?.lanPort ?? 0
    )
      .then((vid) => setVaultId(vid))
      .catch(() => undefined);

    const unsub = subscribeUserEcosystem(user.uid, {
      onProfile: setProfile,
      onSubjects: setSubjects,
      onTopics: setTopics,
      onLogs: setLogs,
      onActivityEvents: setActivityEvents,
      onAppRules: setAppRules,
      onDevices: setDevices,
      onFocusLease: setActiveLease,
      onMemories: setMemories,
      onAcademicRecords: setAcademicRecords,
      onPseudoRivals: setPseudoRivals,
      onWakeAlarms: setWakeAlarms,
      onTodos: setTodos,
      onCalendarEvents: setCalendarEvents,
      onDDays: setDDays,
      onBooks: setBooks,
      onChallenges: setChallenges,
      onTrustedDevices: setTrustedDevices,
      onPairingInvites: setPairingInvites,
      onAuditLogs: setAuditLogs,
      onError: (msg) => setFocusBanner(msg)
    });

    return () => unsub();
  }, [user, companionHealth?.lanHost, companionHealth?.lanPort]);

  // Step down cleanly if another device takes over our Focus Lease
  useEffect(() => {
    if (!user || !localFocus || localFocus.offlineOnly || !activeLease) return;
    if (
      activeLease.sessionId === localFocus.sessionId &&
      activeLease.ownerDeviceId &&
      activeLease.ownerDeviceId !== localDeviceId &&
      !isLeaseTerminal(activeLease)
    ) {
      saveActiveFocusBackup(user.uid, null);
      setLocalFocus(null);
      setFocusBanner(
        `Focus session transferred to ${activeLease.ownerDeviceName} (${activeLease.ownerPlatform}). Desktop timer stepped down cleanly without duplicate logs.`
      );
    }
  }, [user, localFocus, activeLease, localDeviceId]);

  // 1s Focus Ticker + localStorage crash/reload backup
  useEffect(() => {
    if (!user || !localFocus || localFocus.status !== 'ACTIVE') return;
    const id = window.setInterval(() => {
      setLocalFocus((prev) => {
        if (!prev || prev.status !== 'ACTIVE') return prev;
        const nextSec = prev.elapsedSeconds + 1;
        if (
          profile.novaSoundEnabled &&
          nextSec >= prev.targetMinutes * 60 &&
          chimePlayedRef.current !== prev.sessionId
        ) {
          chimePlayedRef.current = prev.sessionId;
          playCompletionChime();
        }
        saveActiveFocusBackup(user.uid, {
          sessionId: prev.sessionId,
          subjectId: prev.subjectId,
          subjectName: prev.subjectName,
          topicTitle: prev.topicTitle,
          targetMinutes: prev.targetMinutes,
          status: prev.status,
          accumulatedSeconds: nextSec,
          lastTickMs: Date.now(),
          startedEpochMs,
          distractionMinutes: prev.distractionMinutes,
          offlineOnly: prev.offlineOnly
        });
        return { ...prev, elapsedSeconds: nextSec };
      });
    }, 1000);
    return () => window.clearInterval(id);
  }, [user, localFocus?.status, localFocus?.sessionId, profile.novaSoundEnabled, startedEpochMs]);

  // 25s Focus Lease Heartbeat
  useEffect(() => {
    if (!user || !localFocus || localFocus.offlineOnly) return;
    const hb = window.setInterval(() => {
      heartbeatDeskFocusLease({
        userId: user.uid,
        sessionId: localFocus.sessionId,
        status: localFocus.status,
        accumulatedSeconds: localFocus.elapsedSeconds,
        distractionMinutes: localFocus.distractionMinutes
      }).catch(() => undefined);
    }, FOCUS_HEARTBEAT_INTERVAL_MS);
    return () => window.clearInterval(hb);
  }, [user, localFocus]);

  // Offline queue reconciliation
  const reconcileOfflineQueue = useCallback(async () => {
    if (!user || !isOnline || pendingOverlap) return;
    const queue = loadOfflineQueue(user.uid);
    if (queue.length === 0) return;

    const head = queue[0];
    if (!head.userId || head.userId !== user.uid) {
      removeOfflineFocusRecord(user.uid, head.sessionId);
      setOfflineQueue(loadOfflineQueue(user.uid));
      return;
    }
    const overlap = detectOfflineOverlap(head, logs, activeLease);
    if (overlap.hasOverlap) {
      setPendingOverlap({ record: head, overlap });
      return;
    }

    try {
      await completeOrReleaseDeskFocusSession({
        userId: user.uid,
        sessionId: head.sessionId,
        subjectId: head.subjectId,
        subjectName: head.subjectName,
        topicTitle: head.topicTitle,
        dateKey: head.dateKey,
        durationSeconds: head.durationSeconds,
        distractionMinutes: head.distractionMinutes,
        finalStatus: 'COMPLETED',
        focusOutcome: 'COMPLETED',
        reflectionNote: head.reflectionNote
      });
      removeOfflineFocusRecord(user.uid, head.sessionId);
      setOfflineQueue(loadOfflineQueue(user.uid));
      setFocusBanner(`Reconciled offline study log (${head.subjectName}).`);
    } catch {
      // retry later
    }
  }, [user, isOnline, logs, activeLease, pendingOverlap]);

  useEffect(() => {
    if (isOnline && offlineQueue.length > 0 && !pendingOverlap) {
      const t = window.setTimeout(() => {
        void reconcileOfflineQueue();
      }, 1500);
      return () => window.clearTimeout(t);
    }
  }, [isOnline, offlineQueue.length, pendingOverlap, reconcileOfflineQueue]);

  const analytics = buildProgressAnalytics({
    subjects,
    topics,
    logs,
    activityEvents,
    dailyTargetMinutes: profile.dailyTargetMinutes
  });

  async function handleSignIn() {
    setSigningIn(true);
    setAuthError(null);
    try {
      await signInWithGoogleDesk();
    } catch (e) {
      setAuthError((e as Error).message || 'Google Sign-In failed.');
    } finally {
      setSigningIn(false);
    }
  }

  async function handleStartFocus(p: {
    subjectId: string;
    subjectName: string;
    topicTitle: string;
    targetMinutes: number;
  }) {
    if (!user) return;
    const sessionId = `focus_${crypto.randomUUID()}`;
    const nowMs = Date.now();
    const res = await acquireDeskFocusLease({
      userId: user.uid,
      sessionId,
      subjectId: p.subjectId,
      subjectName: p.subjectName,
      topicTitle: p.topicTitle,
      targetMinutes: p.targetMinutes,
      startedEpochMs: nowMs
    });

    if (res.kind === 'CONFLICT') {
      setConflictNotice(res.activeLease);
      return;
    }

    if (res.kind === 'ERROR') {
      setFocusBanner(res.message);
      return;
    }

    const isOffline = res.kind === 'OFFLINE';
    setConflictNotice(null);
    setStartedEpochMs(nowMs);
    const nextLocal: ActiveLocalFocusState = {
      sessionId,
      subjectId: p.subjectId,
      subjectName: p.subjectName,
      topicTitle: p.topicTitle,
      targetMinutes: p.targetMinutes,
      status: 'ACTIVE',
      elapsedSeconds: 0,
      distractionMinutes: 0,
      offlineOnly: isOffline
    };
    setLocalFocus(nextLocal);
    saveActiveFocusBackup(user.uid, {
      ...nextLocal,
      accumulatedSeconds: 0,
      lastTickMs: nowMs,
      startedEpochMs: nowMs
    });
    if (isOffline) {
      setFocusBanner('Offline mode: recording locally. Will reconcile safely upon reconnect.');
    }
  }

  async function handleStartFocusForSubject(subjectId: string, subjectName: string) {
    setActiveTab('focus');
    if (localFocus) return;
    await handleStartFocus({
      subjectId,
      subjectName,
      topicTitle: '',
      targetMinutes: 45
    });
  }

  async function handleTransferHere(lease: FocusSessionLease) {
    if (!user) return;
    const res = await transferFocusLeaseToDesk({
      userId: user.uid,
      expectedSessionId: lease.sessionId,
      expectedVersion: lease.transferVersion
    });
    if (res.kind === 'CONFLICT') {
      setConflictNotice(res.activeLease);
      return;
    }
    if (res.kind === 'ERROR' || res.kind === 'OFFLINE') {
      setFocusBanner(res.kind === 'ERROR' ? res.message : res.reason);
      return;
    }
    setConflictNotice(null);
    const adopted = res.lease;
    setStartedEpochMs(adopted.startedEpochMs);
    const nextLocal: ActiveLocalFocusState = {
      sessionId: adopted.sessionId,
      subjectId: adopted.subjectId,
      subjectName: adopted.subjectName,
      topicTitle: adopted.topicTitle,
      targetMinutes: adopted.targetMinutes,
      status: adopted.status === 'PAUSED' ? 'PAUSED' : 'ACTIVE',
      elapsedSeconds: adopted.accumulatedSeconds,
      distractionMinutes: adopted.distractionMinutes,
      offlineOnly: false
    };
    setLocalFocus(nextLocal);
    saveActiveFocusBackup(user.uid, {
      ...nextLocal,
      accumulatedSeconds: adopted.accumulatedSeconds,
      lastTickMs: Date.now(),
      startedEpochMs: adopted.startedEpochMs
    });
    setFocusBanner(`Transferred active session from ${lease.ownerDeviceName} to NOVA Desk.`);
  }

  async function handlePauseResume() {
    if (!user || !localFocus) return;
    const nextStatus: 'ACTIVE' | 'PAUSED' = localFocus.status === 'ACTIVE' ? 'PAUSED' : 'ACTIVE';
    setLocalFocus({ ...localFocus, status: nextStatus });
    saveActiveFocusBackup(user.uid, {
      ...localFocus,
      status: nextStatus,
      accumulatedSeconds: localFocus.elapsedSeconds,
      lastTickMs: Date.now(),
      startedEpochMs
    });
    if (!localFocus.offlineOnly) {
      await heartbeatDeskFocusLease({
        userId: user.uid,
        sessionId: localFocus.sessionId,
        status: nextStatus,
        accumulatedSeconds: localFocus.elapsedSeconds,
        distractionMinutes: localFocus.distractionMinutes
      }).catch(() => undefined);
    }
  }

  async function handleFinishSession(
    reflectionNote: string,
    outcome: 'COMPLETED' | 'INTERRUPTED'
  ) {
    if (!user || !localFocus) return;
    const snap = localFocus;
    const finalStatus = outcome === 'COMPLETED' ? 'COMPLETED' : 'INTERRUPTED';

    if (snap.offlineOnly || !isOnline) {
      enqueueOfflineFocusRecord(user.uid, {
        userId: user.uid,
        sessionId: snap.sessionId,
        subjectId: snap.subjectId,
        subjectName: snap.subjectName,
        topicTitle: snap.topicTitle,
        dateKey: todayDateKey(),
        startedEpochMs: startedEpochMs || Date.now() - snap.elapsedSeconds * 1000,
        endedEpochMs: Date.now(),
        durationSeconds: snap.elapsedSeconds,
        targetMinutes: snap.targetMinutes,
        distractionMinutes: snap.distractionMinutes,
        reflectionNote,
        deviceId: localDeviceId
      });
      setOfflineQueue(loadOfflineQueue(user.uid));
      saveActiveFocusBackup(user.uid, null);
      setLocalFocus(null);
      setFocusBanner('Session saved locally. Will reconcile & check overlaps once online.');
      return;
    }

    try {
      await completeOrReleaseDeskFocusSession({
        userId: user.uid,
        sessionId: snap.sessionId,
        subjectId: snap.subjectId,
        subjectName: snap.subjectName,
        topicTitle: snap.topicTitle,
        dateKey: todayDateKey(),
        durationSeconds: snap.elapsedSeconds,
        distractionMinutes: snap.distractionMinutes,
        finalStatus,
        focusOutcome: outcome,
        reflectionNote
      });
      saveActiveFocusBackup(user.uid, null);
      setLocalFocus(null);
      setFocusBanner(`Saved verified ${snap.subjectName} log to Firestore.`);
    } catch (e) {
      if (isNetworkOfflineError(e)) {
        enqueueOfflineFocusRecord(user.uid, {
          userId: user.uid,
          sessionId: snap.sessionId,
          subjectId: snap.subjectId,
          subjectName: snap.subjectName,
          topicTitle: snap.topicTitle,
          dateKey: todayDateKey(),
          startedEpochMs: startedEpochMs || Date.now() - snap.elapsedSeconds * 1000,
          endedEpochMs: Date.now(),
          durationSeconds: snap.elapsedSeconds,
          targetMinutes: snap.targetMinutes,
          distractionMinutes: snap.distractionMinutes,
          reflectionNote,
          deviceId: localDeviceId
        });
        setOfflineQueue(loadOfflineQueue(user.uid));
        saveActiveFocusBackup(user.uid, null);
        setLocalFocus(null);
      } else {
        setFocusBanner((e as Error).message || 'Could not save focus session.');
      }
    }
  }

  async function handleCancelSession() {
    if (!user || !localFocus) return;
    const snap = localFocus;
    saveActiveFocusBackup(user.uid, null);
    setLocalFocus(null);
    if (!snap.offlineOnly) {
      await completeOrReleaseDeskFocusSession({
        userId: user.uid,
        sessionId: snap.sessionId,
        subjectId: snap.subjectId,
        subjectName: snap.subjectName,
        topicTitle: snap.topicTitle,
        dateKey: todayDateKey(),
        durationSeconds: snap.elapsedSeconds,
        distractionMinutes: snap.distractionMinutes,
        finalStatus: 'CANCELLED',
        focusOutcome: 'INTERRUPTED',
        reflectionNote: '',
        awardXp: false
      }).catch(() => undefined);
    }
  }

  async function handleResolveOfflineConflict(
    choice: 'KEEP_BOTH' | 'MERGE_NON_OVERLAPPING' | 'DISCARD_LOCAL'
  ) {
    if (!user || !pendingOverlap) return;
    const { record, overlap } = pendingOverlap;
    if (choice === 'DISCARD_LOCAL') {
      removeOfflineFocusRecord(user.uid, record.sessionId);
    } else {
      const durSec =
        choice === 'MERGE_NON_OVERLAPPING'
          ? overlap.nonOverlappingSeconds
          : record.durationSeconds;
      if (durSec >= 60) {
        await completeOrReleaseDeskFocusSession({
          userId: user.uid,
          sessionId: record.sessionId,
          subjectId: record.subjectId,
          subjectName: record.subjectName,
          topicTitle: record.topicTitle,
          dateKey: record.dateKey,
          durationSeconds: durSec,
          distractionMinutes: record.distractionMinutes,
          finalStatus: 'COMPLETED',
          focusOutcome: 'COMPLETED',
          reflectionNote: record.reflectionNote
        });
      }
      removeOfflineFocusRecord(user.uid, record.sessionId);
    }
    setPendingOverlap(null);
    setOfflineQueue(loadOfflineQueue(user.uid));
  }

  if (!authReady) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-nova-bg text-sm text-nova-muted">
        Initializing NOVA Desk...
      </div>
    );
  }

  if (!configured || !user) {
    return (
      <AuthGateScreen
        configured={configured}
        signingIn={signingIn}
        error={authError}
        onSignIn={handleSignIn}
      />
    );
  }

  const mascotMood: CompanionMood = localFocus
    ? 'STUDYING'
    : analytics.todayVerifiedMinutes >= profile.dailyTargetMinutes
    ? 'CELEBRATING'
    : analytics.consecutiveMissedTargetDays >= 2
    ? 'WORRIED'
    : analytics.todayVerifiedMinutes > 0
    ? 'HAPPY'
    : 'MOTIVATING';

  const statusNote = localFocus
    ? `Locked in on ${localFocus.subjectName}. Keep Chrome distractions quiet until your sprint finishes.`
    : analytics.todayVerifiedMinutes >= profile.dailyTargetMinutes
    ? `Daily target hit (${analytics.todayVerifiedMinutes}m verified)! Ready for bonus revision or rest.`
    : `${Math.max(0, profile.dailyTargetMinutes - analytics.todayVerifiedMinutes)}m verified remaining for today's goal.`;

  return (
    <LayoutShell
      activeTab={activeTab}
      onSelectTab={setActiveTab}
      profile={profile}
      devices={devices}
      activeLease={activeLease}
      localDeviceId={localDeviceId}
      todayVerifiedMin={analytics.todayVerifiedMinutes}
      streakDays={analytics.currentStreakDays}
      isOnline={isOnline}
      transportMode={isOnline ? 'SECURE_RELAY' : 'OFFLINE'}
      companionConnected={Boolean(companionHealth)}
      localFocusSeconds={localFocus?.elapsedSeconds ?? 0}
      isLocalFocusing={Boolean(localFocus)}
      mood={mascotMood}
      statusNote={statusNote}
    >
      {activeTab === 'home' && (
        <HomePage
          profile={profile}
          analytics={analytics}
          subjects={subjects}
          topics={topics}
          logs={logs}
          ddays={ddays}
          books={books}
          activeLease={activeLease}
          localDeviceId={localDeviceId}
          localFocusSeconds={localFocus?.elapsedSeconds ?? 0}
          isLocalFocusing={Boolean(localFocus)}
          onStartFocusForSubject={(sid, sname) => {
            void handleStartFocusForSubject(sid, sname);
          }}
          onOpenFocus={() => setActiveTab('focus')}
          onOpenPlanner={() => setActiveTab('planner')}
          onOpenStatistics={() => setActiveTab('statistics')}
          onToggleTopic={(tid, comp) => toggleTopicCompleted(user.uid, tid, comp)}
          onSaveManualLog={(p) =>
            recordManualStudyLog({ userId: user.uid, dateKey: todayDateKey(), ...p })
          }
          onUpsertBook={(b) => upsertBookDesk(user.uid, b)}
          onDeleteBook={(bid) => deleteBookDesk(user.uid, bid)}
        />
      )}

      {activeTab === 'todo' && (
        <TodoPage
          todos={todos}
          subjects={subjects}
          onUpsertTodo={(item) => upsertTodoDesk(user.uid, item)}
          onDeleteTodo={(id) => deleteTodoDesk(user.uid, id)}
        />
      )}

      {activeTab === 'calendar' && (
        <CalendarPage
          events={calendarEvents}
          ddays={ddays}
          logs={logs}
          subjects={subjects}
          onUpsertEvent={(ev) => upsertCalendarEventDesk(user.uid, ev)}
          onDeleteEvent={(id) => deleteCalendarEventDesk(user.uid, id)}
          onUpsertDDay={(d) => upsertDDayDesk(user.uid, d)}
          onDeleteDDay={(id) => deleteDDayDesk(user.uid, id)}
        />
      )}

      {activeTab === 'statistics' && (
        <StatisticsPage
          profile={profile}
          analytics={analytics}
          subjects={subjects}
          logs={logs}
          books={books}
        />
      )}

      {activeTab === 'battle' && (
        <BattlePage
          profile={profile}
          analytics={analytics}
          subjects={subjects}
          topics={topics}
          logs={logs}
          rivals={pseudoRivals}
          challenges={challenges}
          isFocusing={Boolean(localFocus && localFocus.status === 'ACTIVE')}
          activeFocusSubject={localFocus?.subjectName ?? ''}
          activeFocusElapsedMin={Math.floor((localFocus?.elapsedSeconds ?? 0) / 60)}
          activeFocusElapsedSec={localFocus?.elapsedSeconds ?? 0}
          activeFocusTargetMin={localFocus?.targetMinutes ?? 25}
          onSaveRival={(r) => savePseudoRival(user.uid, r)}
          onSeedStarters={() => seedStarterPseudoRivals(user.uid)}
          onDeleteRival={(rid) => deletePseudoRival(user.uid, rid)}
          onUpsertChallenge={(c) => upsertChallengeDesk(user.uid, c)}
        />
      )}

      {activeTab === 'planner' && (
        <PlannerPage
          subjects={subjects}
          topics={topics}
          onAddSubject={(p) => addStudySubject({ userId: user.uid, ...p })}
          onDeleteSubject={(sid, tids) => deleteStudySubjectAndTopics(user.uid, sid, tids)}
          onAddTopic={(p) => addStudyTopic({ userId: user.uid, ...p })}
          onToggleTopic={(tid, comp) => toggleTopicCompleted(user.uid, tid, comp)}
          onDeleteTopic={(tid) => deleteStudyTopic(user.uid, tid)}
        />
      )}

      {activeTab === 'focus' && (
        <FocusPage
          subjects={subjects}
          localDeviceId={localDeviceId}
          activeLease={activeLease}
          localFocus={localFocus}
          conflictNotice={conflictNotice}
          offlineQueue={offlineQueue}
          pendingOverlap={pendingOverlap}
          bannerMessage={focusBanner}
          onDismissBanner={() => setFocusBanner(null)}
          onStartSession={handleStartFocus}
          onTransferHere={handleTransferHere}
          onPauseResume={handlePauseResume}
          onFinishSession={handleFinishSession}
          onCancelSession={handleCancelSession}
          onResolveOfflineConflict={handleResolveOfflineConflict}
          onRetryOfflineQueue={reconcileOfflineQueue}
        />
      )}

      {activeTab === 'profile' && (
        <ProfilePage
          profile={profile}
          memories={memories}
          records={academicRecords}
          subjects={subjects}
          onSaveProfile={(patch) => updateUserProfileFields(user.uid, patch)}
          onSaveMemory={(m) => savePersonalMemory({ userId: user.uid, ...m })}
          onDeleteMemory={(mid) => deletePersonalMemory(user.uid, mid)}
          onAddRecord={(r) => addAcademicRecord({ userId: user.uid, ...r })}
          onDeleteRecord={(rid) => deleteAcademicRecord(user.uid, rid)}
        />
      )}

      {activeTab === 'devices' && (
        <DevicesPage
          devices={devices}
          localDeviceId={localDeviceId}
          activeLease={activeLease}
          appRules={appRules}
          wakeAlarms={wakeAlarms}
          vaultId={vaultId || `vault_${user.uid}`}
          trustedDevices={trustedDevices}
          pairingInvites={pairingInvites}
          auditLogs={auditLogs}
          companionHealth={companionHealth}
          bridgeToken={bridgeToken}
          onSaveBridgeToken={handleSaveBridgeToken}
          onClaimPairingCode={(codeOrQr) => claimPairingInviteFromDesk(codeOrQr)}
          onApproveInvite={(inv) =>
            approvePairingInviteFromDesk(vaultId || `vault_${user.uid}`, inv)
          }
          onRevokeTrustedDevice={(did) =>
            revokeVaultTrustedDevice(vaultId || `vault_${user.uid}`, did)
          }
          onRenameDevice={(did, name) => renameDeviceDoc(user.uid, did, name)}
          onRevokeDevice={(did) => revokeDeviceDoc(user.uid, did)}
          onRemoveDevice={(did) => removeDeviceDoc(user.uid, did)}
          onTransferLeaseHere={async (lease) => {
            await handleTransferHere(lease);
            setActiveTab('focus');
          }}
          onUpsertRule={(p) => upsertAppRuleDoc({ userId: user.uid, ...p })}
          onDeleteRule={(rid) => deleteAppRuleDoc(user.uid, rid)}
        />
      )}

      {activeTab === 'settings' && (
        <SettingsPage
          profile={profile}
          offlineQueueCount={offlineQueue.length}
          companionHealth={companionHealth}
          bridgeToken={bridgeToken}
          onSaveBridgeToken={handleSaveBridgeToken}
          onSaveSettings={(patch) => updateUserProfileFields(user.uid, patch)}
          onSignOut={async (preserveOfflineQueue) => {
            saveActiveFocusBackup(user.uid, null);
            setLocalFocus(null);
            if (!preserveOfflineQueue) {
              clearOfflineQueue(user.uid);
              setOfflineQueue([]);
            }
            await signOutAndPurgeLocalData(
              preserveOfflineQueue ? { preserveOfflineQueueForUid: user.uid } : undefined
            );
          }}
        />
      )}
    </LayoutShell>
  );
}

