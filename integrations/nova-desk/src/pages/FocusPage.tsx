import { useState } from 'react';
import {
  AlertTriangle,
  ArrowRightLeft,
  BellRing,
  CheckCircle2,
  Pause,
  Play,
  Square,
  WifiOff,
  XCircle
} from 'lucide-react';
import { formatDurationHms } from '../lib/dateUtils';
import type { OfflineOverlapResult } from '../lib/focusLease';
import type {
  FocusSessionLease,
  OfflinePendingFocusRecord,
  StudySubject
} from '../lib/models';
import { computeLeaseLiveElapsedSeconds, isLeaseHeldByOtherDevice } from '../lib/focusLease';

export interface ActiveLocalFocusState {
  sessionId: string;
  subjectId: string;
  subjectName: string;
  topicTitle: string;
  targetMinutes: number;
  status: 'ACTIVE' | 'PAUSED';
  elapsedSeconds: number;
  distractionMinutes: number;
  offlineOnly: boolean;
}

interface FocusPageProps {
  subjects: StudySubject[];
  localDeviceId: string;
  activeLease: FocusSessionLease | null;
  localFocus: ActiveLocalFocusState | null;
  conflictNotice: FocusSessionLease | null;
  offlineQueue: OfflinePendingFocusRecord[];
  pendingOverlap: { record: OfflinePendingFocusRecord; overlap: OfflineOverlapResult } | null;
  bannerMessage: string | null;
  onDismissBanner: () => void;
  onStartSession: (p: {
    subjectId: string;
    subjectName: string;
    topicTitle: string;
    targetMinutes: number;
  }) => Promise<void>;
  onTransferHere: (lease: FocusSessionLease) => Promise<void>;
  onPauseResume: () => Promise<void>;
  onFinishSession: (reflectionNote: string, completedOutcome: 'COMPLETED' | 'INTERRUPTED') => Promise<void>;
  onCancelSession: () => Promise<void>;
  onResolveOfflineConflict: (choice: 'KEEP_BOTH' | 'MERGE_NON_OVERLAPPING' | 'DISCARD_LOCAL') => Promise<void>;
  onRetryOfflineQueue: () => Promise<void>;
}

export function FocusPage({
  subjects,
  localDeviceId,
  activeLease,
  localFocus,
  conflictNotice,
  offlineQueue,
  pendingOverlap,
  bannerMessage,
  onDismissBanner,
  onStartSession,
  onTransferHere,
  onPauseResume,
  onFinishSession,
  onCancelSession,
  onResolveOfflineConflict,
  onRetryOfflineQueue
}: FocusPageProps) {
  const [selectedSubjectId, setSelectedSubjectId] = useState(subjects[0]?.id ?? 'general_focus');
  const [topicTitle, setTopicTitle] = useState('');
  const [targetMinutes, setTargetMinutes] = useState(45);
  const [reflectionNote, setReflectionNote] = useState('');
  const [busy, setBusy] = useState(false);

  const nowMs = Date.now();
  const remoteHeldLease = isLeaseHeldByOtherDevice(activeLease, localDeviceId, nowMs)
    ? activeLease
    : null;
  const effectiveConflict = conflictNotice ?? remoteHeldLease;

  async function handleStart(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    try {
      const sub = subjects.find((s) => s.id === selectedSubjectId);
      await onStartSession({
        subjectId: sub?.id ?? 'general_focus',
        subjectName: sub?.name ?? 'Focused Study',
        topicTitle: topicTitle.trim(),
        targetMinutes
      });
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <h2 className="text-2xl font-extrabold text-white">Focus Timer &amp; Cross-Device Lease</h2>
        <p className="text-sm text-nova-muted">
          One active Focus Lease per account guarantees zero duplicate logs between NOVA Mobile &amp;
          NOVA Desk.
        </p>
      </div>

      {bannerMessage && (
        <div className="flex items-center justify-between gap-3 rounded-xl border border-indigo-400/40 bg-indigo-500/15 px-4 py-3 text-sm text-indigo-100">
          <span className="flex items-center gap-2">
            <BellRing className="h-4 w-4 text-indigo-300" />
            {bannerMessage}
          </span>
          <button
            type="button"
            onClick={onDismissBanner}
            className="text-xs font-semibold text-indigo-200 underline"
          >
            Dismiss
          </button>
        </div>
      )}

      {/* Offline Overlap Reconciliation Prompt */}
      {pendingOverlap && (
        <section className="nova-card space-y-3 border-amber-500/50 bg-amber-500/10 p-5">
          <div className="flex items-center gap-2 text-base font-bold text-amber-200">
            <AlertTriangle className="h-5 w-5" /> Offline Session Overlap Detected on Reconnect
          </div>
          <p className="text-sm text-amber-100/90">
            Your offline session ({pendingOverlap.record.subjectName},{' '}
            {Math.round(pendingOverlap.record.durationSeconds / 60)}m) overlaps with{' '}
            {pendingOverlap.overlap.overlappingLog
              ? `a cloud Study Log (${pendingOverlap.overlap.overlappingLog.subjectName})`
              : `an active session on ${pendingOverlap.overlap.overlappingLease?.ownerDeviceName ?? 'another device'}`}
            . Non-overlapping remainder: {Math.floor(pendingOverlap.overlap.nonOverlappingSeconds / 60)}m.
          </p>
          <div className="flex flex-wrap gap-2.5">
            <button
              type="button"
              onClick={() => onResolveOfflineConflict('MERGE_NON_OVERLAPPING')}
              className="nova-btn-primary"
            >
              Merge Non-Overlapping Only
            </button>
            <button
              type="button"
              onClick={() => onResolveOfflineConflict('KEEP_BOTH')}
              className="nova-btn-secondary"
            >
              Keep Local Log
            </button>
            <button
              type="button"
              onClick={() => onResolveOfflineConflict('DISCARD_LOCAL')}
              className="nova-btn-danger"
            >
              Discard Duplicate
            </button>
          </div>
        </section>
      )}

      {/* Conflict / Remote Active Session Handoff Banner */}
      {!localFocus && effectiveConflict && (
        <section className="nova-card space-y-4 border-amber-500/50 p-6">
          <div className="flex items-start justify-between gap-4">
            <div>
              <span className="inline-flex items-center gap-1.5 rounded-full bg-amber-500/20 px-3 py-1 text-xs font-bold text-amber-200">
                <ArrowRightLeft className="h-3.5 w-3.5" />{' '}
                {effectiveConflict.ownerDeviceId === localDeviceId
                  ? 'Active in Another Browser Tab'
                  : 'Active on Another Device'}
              </span>
              <h3 className="mt-2 text-lg font-bold text-white">
                {effectiveConflict.ownerDeviceId === localDeviceId
                  ? 'Focus session is already running in another tab on this browser'
                  : `Focus session currently active on ${effectiveConflict.ownerDeviceName} (${effectiveConflict.ownerPlatform})`}
              </h3>
              <p className="mt-1 text-sm text-nova-muted">
                Subject: <strong>{effectiveConflict.subjectName}</strong>{' '}
                {effectiveConflict.topicTitle ? `• ${effectiveConflict.topicTitle}` : ''} • Elapsed:{' '}
                <span className="font-mono font-bold text-white">
                  {formatDurationHms(computeLeaseLiveElapsedSeconds(effectiveConflict, nowMs))}
                </span>{' '}
                / {effectiveConflict.targetMinutes}m
              </p>
            </div>
          </div>
          <div className="flex flex-wrap gap-3">
            <button
              type="button"
              disabled={busy}
              onClick={async () => {
                setBusy(true);
                try {
                  await onTransferHere(effectiveConflict);
                } finally {
                  setBusy(false);
                }
              }}
              className="nova-btn-primary"
            >
              <ArrowRightLeft className="h-4 w-4" />
              Transfer Session to This Device
            </button>
          </div>
        </section>
      )}

      {/* Active Local Timer */}
      {localFocus ? (
        <section className="nova-card space-y-6 border-indigo-500/40 p-6">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <div className="flex items-center gap-2">
                <span
                  className={`rounded-full px-2.5 py-0.5 text-xs font-bold ${
                    localFocus.status === 'ACTIVE'
                      ? 'bg-emerald-500/20 text-emerald-300'
                      : 'bg-amber-500/20 text-amber-300'
                  }`}
                >
                  {localFocus.status}
                </span>
                {localFocus.offlineOnly && (
                  <span className="inline-flex items-center gap-1 rounded-full bg-amber-500/20 px-2.5 py-0.5 text-xs font-bold text-amber-200">
                    <WifiOff className="h-3 w-3" /> Offline Local Mode
                  </span>
                )}
              </div>
              <h3 className="mt-2 text-xl font-extrabold text-white">{localFocus.subjectName}</h3>
              {localFocus.topicTitle && (
                <p className="text-sm text-nova-muted">{localFocus.topicTitle}</p>
              )}
            </div>
            <div className="text-right">
              <p className="text-xs uppercase tracking-wider text-nova-muted">Target</p>
              <p className="text-lg font-bold text-indigo-300">{localFocus.targetMinutes} min</p>
            </div>
          </div>

          {/* Clock */}
          <div className="flex flex-col items-center justify-center rounded-2xl bg-nova-bg/80 py-10">
            <p className="font-mono text-6xl font-black tracking-tight text-white">
              {formatDurationHms(localFocus.elapsedSeconds)}
            </p>
            <div className="mt-5 h-2 w-3/4 max-w-md overflow-hidden rounded-full bg-nova-surfaceAlt">
              <div
                className="h-full rounded-full bg-gradient-to-r from-indigo-500 to-emerald-400 transition-all"
                style={{
                  width: `${Math.min(
                    100,
                    Math.round((localFocus.elapsedSeconds / (localFocus.targetMinutes * 60)) * 100)
                  )}%`
                }}
              />
            </div>
          </div>

          <input
            type="text"
            value={reflectionNote}
            onChange={(e) => setReflectionNote(e.target.value)}
            placeholder="Optional session reflection note before saving..."
            className="nova-input"
          />

          <div className="flex flex-wrap items-center gap-3">
            <button type="button" onClick={onPauseResume} className="nova-btn-secondary">
              {localFocus.status === 'ACTIVE' ? (
                <>
                  <Pause className="h-4 w-4" /> Pause
                </>
              ) : (
                <>
                  <Play className="h-4 w-4" /> Resume
                </>
              )}
            </button>
            <button
              type="button"
              onClick={() => onFinishSession(reflectionNote, 'COMPLETED')}
              className="nova-btn-primary"
            >
              <CheckCircle2 className="h-4 w-4" /> Finish &amp; Save Verified Log
            </button>
            <button
              type="button"
              onClick={() => onFinishSession(reflectionNote, 'INTERRUPTED')}
              className="nova-btn-secondary"
            >
              <Square className="h-4 w-4" /> End Early
            </button>
            <button type="button" onClick={onCancelSession} className="nova-btn-danger ml-auto">
              <XCircle className="h-4 w-4" /> Cancel
            </button>
          </div>
        </section>
      ) : (
        /* Start New Session Form */
        <form onSubmit={handleStart} className="nova-card space-y-5 p-6">
          <h3 className="text-lg font-bold text-white">Start New Focus Sprint</h3>
          <div className="grid gap-4 sm:grid-cols-3">
            <div>
              <label className="mb-1.5 block text-xs font-semibold text-nova-muted">Subject</label>
              <select
                value={selectedSubjectId}
                onChange={(e) => setSelectedSubjectId(e.target.value)}
                className="nova-input"
              >
                {subjects.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name}
                  </option>
                ))}
                <option value="general_focus">General Focused Study</option>
              </select>
            </div>
            <div>
              <label className="mb-1.5 block text-xs font-semibold text-nova-muted">
                Topic / Goal
              </label>
              <input
                type="text"
                value={topicTitle}
                onChange={(e) => setTopicTitle(e.target.value)}
                placeholder="e.g. Chapter 4 Problem Set"
                className="nova-input"
              />
            </div>
            <div>
              <label className="mb-1.5 block text-xs font-semibold text-nova-muted">
                Duration Preset
              </label>
              <div className="flex gap-1.5">
                {[25, 45, 60, 90].map((m) => (
                  <button
                    key={m}
                    type="button"
                    onClick={() => setTargetMinutes(m)}
                    className={`flex-1 rounded-xl py-2.5 text-xs font-bold ${
                      targetMinutes === m
                        ? 'bg-indigo-500 text-white'
                        : 'bg-nova-surfaceAlt text-nova-muted hover:text-white'
                    }`}
                  >
                    {m}m
                  </button>
                ))}
              </div>
            </div>
          </div>

          <button type="submit" disabled={busy} className="nova-btn-primary">
            <Play className="h-4 w-4" />
            {busy ? 'Acquiring Cross-Device Lease...' : `Start ${targetMinutes}-Minute Focus Timer`}
          </button>
        </form>
      )}

      {/* Offline Pending Queue */}
      {offlineQueue.length > 0 && (
        <section className="nova-card space-y-3 p-5">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold text-amber-200">
              Pending Offline Study Logs ({offlineQueue.length})
            </h3>
            <button type="button" onClick={onRetryOfflineQueue} className="nova-btn-secondary py-1.5 text-xs">
              Reconcile Now
            </button>
          </div>
          {offlineQueue.map((item) => (
            <div
              key={item.sessionId}
              className="flex items-center justify-between rounded-xl bg-nova-surfaceAlt/60 px-3.5 py-2 text-xs"
            >
              <span>
                {item.subjectName} ({item.dateKey}) — {Math.round(item.durationSeconds / 60)}m
              </span>
              <span className="text-amber-300">Awaiting sync verification</span>
            </div>
          ))}
        </section>
      )}
    </div>
  );
}
