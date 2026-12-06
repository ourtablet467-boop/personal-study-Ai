import type { FocusSessionLease, OfflinePendingFocusRecord, StudyLog } from './models';

export const FOCUS_LEASE_TTL_MS = 90_000;
export const FOCUS_HEARTBEAT_INTERVAL_MS = 25_000;

export function isLeaseTerminal(lease: Pick<FocusSessionLease, 'status'>): boolean {
  return (
    lease.status === 'COMPLETED' ||
    lease.status === 'INTERRUPTED' ||
    lease.status === 'CANCELLED'
  );
}

export function isLeaseExpired(
  lease: Pick<FocusSessionLease, 'leaseExpiresAt'>,
  nowEpochMs: number = Date.now()
): boolean {
  return !lease.leaseExpiresAt || lease.leaseExpiresAt <= 0 || lease.leaseExpiresAt <= nowEpochMs;
}

export function isLeaseHeldByOtherDevice(
  lease: FocusSessionLease | null | undefined,
  localDeviceId: string,
  nowEpochMs: number = Date.now()
): boolean {
  if (!lease) return false;
  return (
    lease.sessionId.trim().length > 0 &&
    !isLeaseTerminal(lease) &&
    !isLeaseExpired(lease, nowEpochMs) &&
    lease.ownerDeviceId.trim().length > 0 &&
    lease.ownerDeviceId !== localDeviceId
  );
}

/**
 * Checks whether an existing lease conflicts with starting/resuming [candidateSessionId]
 * from [localDeviceId]. Different active sessions on the SAME device (e.g. another browser tab)
 * also conflict instead of silently overwriting, while resuming the same sessionId on the same
 * device is permitted.
 */
export function isLeaseConflict(
  lease: FocusSessionLease | null | undefined,
  localDeviceId: string,
  candidateSessionId: string,
  nowEpochMs: number = Date.now()
): boolean {
  if (!lease) return false;
  if (
    lease.sessionId.trim().length === 0 ||
    isLeaseTerminal(lease) ||
    isLeaseExpired(lease, nowEpochMs)
  ) {
    return false;
  }
  if (lease.ownerDeviceId.trim().length > 0 && lease.ownerDeviceId !== localDeviceId) {
    return true;
  }
  return lease.sessionId !== candidateSessionId;
}

export function computeLeaseLiveElapsedSeconds(
  lease: FocusSessionLease,
  nowEpochMs: number = Date.now()
): number {
  if (lease.status !== 'ACTIVE') {
    return Math.max(0, lease.accumulatedSeconds);
  }
  const anchor = lease.lastHeartbeatAt > 0 ? lease.lastHeartbeatAt : lease.startedEpochMs;
  const deltaSec = anchor > 0 && nowEpochMs > anchor ? Math.floor((nowEpochMs - anchor) / 1000) : 0;
  return Math.min(43200, Math.max(0, lease.accumulatedSeconds + deltaSec));
}

export interface ActiveDeskFocusBackup {
  sessionId: string;
  subjectId: string;
  subjectName: string;
  topicTitle: string;
  targetMinutes: number;
  status: 'ACTIVE' | 'PAUSED';
  accumulatedSeconds: number;
  lastTickMs: number;
  startedEpochMs: number;
  distractionMinutes: number;
  offlineOnly: boolean;
}

const ACTIVE_BACKUP_KEY_PREFIX = 'nova_desk_active_focus_';
const OFFLINE_QUEUE_KEY_PREFIX = 'nova_desk_offline_queue_';

export function offlineQueueStorageKey(userId: string): string {
  return `${OFFLINE_QUEUE_KEY_PREFIX}${userId}`;
}

export function saveActiveFocusBackup(userId: string, backup: ActiveDeskFocusBackup | null): void {
  try {
    const key = `${ACTIVE_BACKUP_KEY_PREFIX}${userId}`;
    if (!backup) {
      window.localStorage.removeItem(key);
    } else {
      window.localStorage.setItem(key, JSON.stringify(backup));
    }
  } catch {
    // ignore
  }
}

export function loadActiveFocusBackup(userId: string): ActiveDeskFocusBackup | null {
  try {
    const raw = window.localStorage.getItem(`${ACTIVE_BACKUP_KEY_PREFIX}${userId}`);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as ActiveDeskFocusBackup;
    if (!parsed || !parsed.sessionId) return null;
    return parsed;
  } catch {
    return null;
  }
}

export function loadOfflineQueue(userId: string): OfflinePendingFocusRecord[] {
  if (!userId) return [];
  try {
    const raw = window.localStorage.getItem(offlineQueueStorageKey(userId));
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    return (parsed as OfflinePendingFocusRecord[]).filter(
      (r) =>
        Boolean(r) &&
        typeof r.sessionId === 'string' &&
        r.sessionId.trim().length > 0 &&
        r.userId === userId
    );
  } catch {
    return [];
  }
}

export function enqueueOfflineFocusRecord(userId: string, record: OfflinePendingFocusRecord): void {
  if (!userId) return;
  if (record.userId && record.userId !== userId) {
    throw new Error('Refusing to enqueue offline focus record for mismatched user.');
  }
  const boundRecord: OfflinePendingFocusRecord = { ...record, userId };
  const existing = loadOfflineQueue(userId).filter((r) => r.sessionId !== boundRecord.sessionId);
  existing.push(boundRecord);
  try {
    window.localStorage.setItem(offlineQueueStorageKey(userId), JSON.stringify(existing));
  } catch {
    // ignore
  }
}

export function removeOfflineFocusRecord(userId: string, sessionId: string): void {
  if (!userId) return;
  const remaining = loadOfflineQueue(userId).filter((r) => r.sessionId !== sessionId);
  try {
    if (remaining.length === 0) {
      window.localStorage.removeItem(offlineQueueStorageKey(userId));
    } else {
      window.localStorage.setItem(offlineQueueStorageKey(userId), JSON.stringify(remaining));
    }
  } catch {
    // ignore
  }
}

export function clearOfflineQueue(userId: string): void {
  if (!userId) return;
  try {
    window.localStorage.removeItem(offlineQueueStorageKey(userId));
  } catch {
    // ignore
  }
}

export interface OfflineOverlapResult {
  hasOverlap: boolean;
  overlappingLog: StudyLog | null;
  overlappingLease: FocusSessionLease | null;
  nonOverlappingSeconds: number;
}

export function detectOfflineOverlap(
  pending: OfflinePendingFocusRecord,
  existingLogs: StudyLog[],
  activeLease: FocusSessionLease | null
): OfflineOverlapResult {
  const pStart = pending.startedEpochMs;
  const pEnd = Math.max(pStart, pending.endedEpochMs);

  let overlappingLog: StudyLog | null = null;
  let overlapMs = 0;

  for (const log of existingLogs) {
    if (log.sessionId && log.sessionId === pending.sessionId) {
      return {
        hasOverlap: true,
        overlappingLog: log,
        overlappingLease: null,
        nonOverlappingSeconds: 0
      };
    }
    if (log.dateKey !== pending.dateKey || log.source === 'MANUAL') continue;
    const durMs = (log.durationSeconds > 0 ? log.durationSeconds : log.studiedMinutes * 60) * 1000;
    const logEnd = log.createdAtMs;
    const logStart = logEnd > 0 ? logEnd - durMs : 0;
    if (logStart > 0 && logEnd > logStart) {
      const iStart = Math.max(pStart, logStart);
      const iEnd = Math.min(pEnd, logEnd);
      if (iEnd > iStart) {
        overlappingLog = log;
        overlapMs += iEnd - iStart;
      }
    }
  }

  let overlappingLease: FocusSessionLease | null = null;
  if (
    activeLease &&
    activeLease.sessionId !== pending.sessionId &&
    activeLease.ownerDeviceId !== pending.deviceId &&
    !isLeaseTerminal(activeLease)
  ) {
    const lStart = activeLease.startedEpochMs;
    const lEnd = Math.max(lStart, activeLease.lastHeartbeatAt || lStart);
    const iStart = Math.max(pStart, lStart);
    const iEnd = Math.min(pEnd, lEnd);
    if (iEnd > iStart) {
      overlappingLease = activeLease;
      overlapMs += iEnd - iStart;
    }
  }

  const nonOverlappingSeconds = Math.max(0, pending.durationSeconds - Math.floor(overlapMs / 1000));
  return {
    hasOverlap: Boolean(overlappingLog || overlappingLease),
    overlappingLog,
    overlappingLease,
    nonOverlappingSeconds
  };
}
