import { describe, expect, it } from 'vitest';
import { purgeDeskLocalStorageOnSignOut } from '../firebase';
import {
  clearOfflineQueue,
  enqueueOfflineFocusRecord,
  isLeaseConflict,
  loadOfflineQueue,
  offlineQueueStorageKey,
  removeOfflineFocusRecord
} from '../focusLease';
import type { FocusSessionLease } from '../models';
import {
  executeAcquireDeskFocusLeaseTx,
  executeCompleteOrReleaseLeaseTx,
  executeHeartbeatDeskFocusLeaseTx,
  executeTransferFocusLeaseTx,
  type TxAdapter
} from '../repository';

class MemoryStorage implements Pick<Storage, 'length' | 'key' | 'getItem' | 'setItem' | 'removeItem'> {
  private map = new Map<string, string>();
  get length(): number {
    return this.map.size;
  }
  key(index: number): string | null {
    return Array.from(this.map.keys())[index] ?? null;
  }
  getItem(key: string): string | null {
    return this.map.get(key) ?? null;
  }
  setItem(key: string, value: string): void {
    this.map.set(key, value);
  }
  removeItem(key: string): void {
    this.map.delete(key);
  }
}

function createStrictMockFirestoreTx(store: Map<string, Record<string, unknown>>): {
  tx: TxAdapter<string>;
  ops: string[];
} {
  let hasWritten = false;
  const ops: string[] = [];
  const pendingWrites: Array<() => void> = [];

  const tx: TxAdapter<string> = {
    async get(ref: string) {
      if (hasWritten) {
        throw new Error(
          `Firestore transactions require all reads to be executed before all writes (attempted get(${ref}) after write)`
        );
      }
      ops.push(`GET:${ref}`);
      const docData = store.get(ref);
      return {
        exists: () => Boolean(docData),
        data: () => (docData ? { ...docData } : undefined)
      };
    },
    set(ref: string, data: Record<string, unknown>, options?: { merge?: boolean }) {
      hasWritten = true;
      ops.push(`SET:${ref}`);
      pendingWrites.push(() => {
        const prev = options?.merge ? store.get(ref) ?? {} : {};
        store.set(ref, { ...prev, ...data });
      });
    },
    update(ref: string, data: Record<string, unknown>) {
      hasWritten = true;
      ops.push(`UPDATE:${ref}`);
      pendingWrites.push(() => {
        const prev = store.get(ref);
        if (!prev) throw new Error(`Missing doc for update: ${ref}`);
        const merged = { ...prev, ...data };
        if (
          data.xpPoints &&
          typeof data.xpPoints === 'object' &&
          '__inc' in (data.xpPoints as Record<string, unknown>)
        ) {
          const delta = Number((data.xpPoints as { __inc: number }).__inc);
          merged.xpPoints = Number(prev.xpPoints ?? 0) + delta;
        }
        store.set(ref, merged);
      });
    }
  };

  return {
    tx: {
      ...tx,
      // helper to commit staged writes
      async get(ref: string) {
        return tx.get(ref);
      },
      set(ref: string, data: Record<string, unknown>, options?: { merge?: boolean }) {
        tx.set(ref, data, options);
        pendingWrites.shift()?.();
      },
      update(ref: string, data: Record<string, unknown>) {
        tx.update(ref, data);
        pendingWrites.shift()?.();
      }
    },
    ops
  };
}

describe('NOVA Desk Stabilization: Leases, Read-Before-Write Tx & Offline Queue Safety', () => {
  const now = 1_765_000_000_000;
  const leaseRef = 'users/userA/focusLeases/active';
  const userRef = 'users/userA';

  it('handles all 6 focus lease conflict, resume, transfer, expiration, and heartbeat scenarios', async () => {
    const activeLease: FocusSessionLease = {
      id: 'active',
      userId: 'userA',
      sessionId: 'sess_tab_1',
      subjectId: 'sub_phys',
      subjectName: 'Physics',
      topicTitle: 'Waves',
      targetMinutes: 45,
      status: 'ACTIVE',
      source: 'NOVA_DESK',
      accumulatedSeconds: 120,
      distractionMinutes: 0,
      startedEpochMs: now - 120_000,
      ownerDeviceId: 'desk_browser_1',
      ownerPlatform: 'WEB_DESK',
      ownerDeviceName: 'Desk Chrome',
      lastHeartbeatAt: now - 10_000,
      leaseExpiresAt: now + 80_000,
      transferVersion: 2
    };

    // 1. Same-device different-tab session MUST conflict instead of silently overwriting
    expect(isLeaseConflict(activeLease, 'desk_browser_1', 'sess_tab_2', now)).toBe(true);

    // 2. Same-device same-session resume does NOT conflict
    expect(isLeaseConflict(activeLease, 'desk_browser_1', 'sess_tab_1', now)).toBe(false);

    // 3. Different device conflict
    expect(isLeaseConflict(activeLease, 'android_1', 'sess_mobile_1', now)).toBe(true);

    const store = new Map<string, Record<string, unknown>>([
      [leaseRef, { ...activeLease }]
    ]);

    // Acquiring from Tab 2 on same browser returns CONFLICT
    const tab2Attempt = await executeAcquireDeskFocusLeaseTx(
      createStrictMockFirestoreTx(store).tx,
      leaseRef,
      {
        userId: 'userA',
        sessionId: 'sess_tab_2',
        subjectId: 'sub_math',
        subjectName: 'Math',
        topicTitle: 'Vectors',
        targetMinutes: 30
      },
      { deviceId: 'desk_browser_1', deviceName: 'Desk Chrome', nowMs: now, serverTs: () => now }
    );
    expect(tab2Attempt.kind).toBe('CONFLICT');

    // 4. Transfer with mismatched transferVersion returns CONFLICT
    const staleTransfer = await executeTransferFocusLeaseTx(
      createStrictMockFirestoreTx(store).tx,
      leaseRef,
      { expectedSessionId: 'sess_tab_1', expectedVersion: 1 },
      { deviceId: 'desk_browser_2', deviceName: 'Desk Edge', nowMs: now, serverTs: () => now }
    );
    expect(staleTransfer.kind).toBe('CONFLICT');

    // 5. Heartbeat on expired lease MUST NOT revive it
    const expiredStore = new Map<string, Record<string, unknown>>([
      [leaseRef, { ...activeLease, leaseExpiresAt: now - 1 }]
    ]);
    const expiredHb = await executeHeartbeatDeskFocusLeaseTx(
      createStrictMockFirestoreTx(expiredStore).tx,
      leaseRef,
      { sessionId: 'sess_tab_1', status: 'ACTIVE', accumulatedSeconds: 200, distractionMinutes: 0 },
      { deviceId: 'desk_browser_1', nowMs: now, serverTs: () => now }
    );
    expect(expiredHb).toBe(false);

    // 6. Expired or terminal lease allows safe takeover
    const expiredAcquire = await executeAcquireDeskFocusLeaseTx(
      createStrictMockFirestoreTx(expiredStore).tx,
      leaseRef,
      {
        userId: 'userA',
        sessionId: 'sess_tab_2',
        subjectId: 'sub_math',
        subjectName: 'Math',
        topicTitle: 'Vectors',
        targetMinutes: 30
      },
      { deviceId: 'desk_browser_1', deviceName: 'Desk Chrome', nowMs: now, serverTs: () => now }
    );
    expect(expiredAcquire.kind).toBe('ACQUIRED');

    const terminalStore = new Map<string, Record<string, unknown>>([
      [leaseRef, { ...activeLease, status: 'COMPLETED' }]
    ]);
    const terminalHb = await executeHeartbeatDeskFocusLeaseTx(
      createStrictMockFirestoreTx(terminalStore).tx,
      leaseRef,
      { sessionId: 'sess_tab_1', status: 'ACTIVE', accumulatedSeconds: 200, distractionMinutes: 0 },
      { deviceId: 'desk_browser_1', nowMs: now, serverTs: () => now }
    );
    expect(terminalHb).toBe(false);

    const terminalAcquire = await executeAcquireDeskFocusLeaseTx(
      createStrictMockFirestoreTx(terminalStore).tx,
      leaseRef,
      {
        userId: 'userA',
        sessionId: 'sess_tab_3',
        subjectId: 'sub_math',
        subjectName: 'Math',
        topicTitle: 'Integrals',
        targetMinutes: 25
      },
      { deviceId: 'desk_browser_1', deviceName: 'Desk Chrome', nowMs: now, serverTs: () => now }
    );
    expect(terminalAcquire.kind).toBe('ACQUIRED');
  });

  it('executes ALL Firestore reads before writes in completeOrRelease and awards XP once idempotently', async () => {
    const store = new Map<string, Record<string, unknown>>([
      [userRef, { userId: 'userA', xpPoints: 100 }],
      [
        leaseRef,
        {
          userId: 'userA',
          sessionId: 'sess_fin_1',
          ownerDeviceId: 'desk_1',
          status: 'ACTIVE'
        }
      ]
    ]);
    const logRef = 'users/userA/studyLogs/sess_fin_1';

    const mock1 = createStrictMockFirestoreTx(store);
    const firstResult = await executeCompleteOrReleaseLeaseTx(
      mock1.tx,
      { leaseRef, logRef, userRef },
      {
        userId: 'userA',
        sessionId: 'sess_fin_1',
        subjectId: 'sub_1',
        subjectName: 'Physics',
        topicTitle: 'Electrostatics',
        dateKey: '2026-12-06',
        durationSeconds: 1800, // 30m -> 30*2 + 15 = 75 XP
        distractionMinutes: 0,
        finalStatus: 'COMPLETED',
        focusOutcome: 'COMPLETED',
        reflectionNote: 'Smooth run'
      },
      {
        deviceId: 'desk_1',
        nowMs: now,
        serverTs: () => now,
        incrementFn: (delta) => ({ __inc: delta })
      }
    );

    expect(firstResult.logWritten).toBe(true);
    expect(firstResult.xpAwarded).toBe(75);
    expect(store.get(userRef)?.xpPoints).toBe(175);
    expect(mock1.ops.slice(0, 2)).toEqual([`GET:${leaseRef}`, `GET:${logRef}`]);

    // Idempotent replay with same sessionId must NOT write log or award XP twice
    const mock2 = createStrictMockFirestoreTx(store);
    const replayResult = await executeCompleteOrReleaseLeaseTx(
      mock2.tx,
      { leaseRef, logRef, userRef },
      {
        userId: 'userA',
        sessionId: 'sess_fin_1',
        subjectId: 'sub_1',
        subjectName: 'Physics',
        topicTitle: 'Electrostatics',
        dateKey: '2026-12-06',
        durationSeconds: 1800,
        distractionMinutes: 0,
        finalStatus: 'COMPLETED',
        focusOutcome: 'COMPLETED',
        reflectionNote: 'Smooth run'
      },
      {
        deviceId: 'desk_1',
        nowMs: now + 5000,
        serverTs: () => now + 5000,
        incrementFn: (delta) => ({ __inc: delta })
      }
    );

    expect(replayResult.logWritten).toBe(false);
    expect(replayResult.xpAwarded).toBe(0);
    expect(store.get(userRef)?.xpPoints).toBe(175);
  });

  it('isolates offline queues per UID and preserves or discards on sign-out only per user choice', () => {
    const storage = new MemoryStorage();
    (globalThis as unknown as { window: { localStorage: MemoryStorage } }).window = {
      localStorage: storage
    };
    storage.setItem('nova_desk_device_id', 'desk_abc123');
    storage.setItem('nova_desk_active_focus_userA', '{"sessionId":"tmp"}');

    enqueueOfflineFocusRecord('userA', {
      userId: 'userA',
      sessionId: 'off_a1',
      subjectId: 's1',
      subjectName: 'Chemistry',
      topicTitle: 'Alkanes',
      dateKey: '2026-12-06',
      startedEpochMs: now - 1500_000,
      endedEpochMs: now,
      durationSeconds: 1500,
      targetMinutes: 25,
      distractionMinutes: 0,
      reflectionNote: 'Offline sprint',
      deviceId: 'desk_abc123'
    });

    // Tampered/mismatched UID enqueue MUST throw
    expect(() =>
      enqueueOfflineFocusRecord('userB', {
        userId: 'userA',
        sessionId: 'off_bad',
        subjectId: 's1',
        subjectName: 'Chemistry',
        topicTitle: 'Bad',
        dateKey: '2026-12-06',
        startedEpochMs: now - 600_000,
        endedEpochMs: now,
        durationSeconds: 600,
        targetMinutes: 25,
        distractionMinutes: 0,
        reflectionNote: '',
        deviceId: 'desk_abc123'
      })
    ).toThrow();

    // User A chooses Keep on sign-out -> active backup cleared, User A queue preserved
    purgeDeskLocalStorageOnSignOut(storage, { preserveOfflineQueueForUid: 'userA' });
    expect(storage.getItem('nova_desk_active_focus_userA')).toBeNull();
    expect(storage.getItem('nova_desk_device_id')).toBe('desk_abc123');
    expect(loadOfflineQueue('userA')).toHaveLength(1);

    // Account B signs in -> sees empty queue and cannot load Account A's queue
    expect(loadOfflineQueue('userB')).toHaveLength(0);

    // Account A signs back in and reconciles -> removes cleanly
    removeOfflineFocusRecord('userA', 'off_a1');
    expect(loadOfflineQueue('userA')).toHaveLength(0);

    // Explicit Discard removes pending queue on sign-out
    enqueueOfflineFocusRecord('userA', {
      userId: 'userA',
      sessionId: 'off_a2',
      subjectId: 's1',
      subjectName: 'Biology',
      topicTitle: 'Cells',
      dateKey: '2026-12-06',
      startedEpochMs: now - 900_000,
      endedEpochMs: now,
      durationSeconds: 900,
      targetMinutes: 15,
      distractionMinutes: 0,
      reflectionNote: '',
      deviceId: 'desk_abc123'
    });
    clearOfflineQueue('userA');
    purgeDeskLocalStorageOnSignOut(storage);
    expect(storage.getItem(offlineQueueStorageKey('userA'))).toBeNull();
  });
});
