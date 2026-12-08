import { useMemo, useState } from 'react';
import {
  AlertCircle,
  BookOpen,
  CalendarDays,
  Flag,
  Pencil,
  Play,
  Plus,
  Timer,
  Trash2
} from 'lucide-react';
import type { FullProgressAnalytics } from '../lib/analytics';
import { formatDurationHms, todayDateKey } from '../lib/dateUtils';
import type {
  DDayCountdown,
  FocusOutcome,
  FocusSessionLease,
  StudyBookRecord,
  StudyLog,
  StudySubject,
  StudyTopic,
  UserProfile
} from '../lib/models';
import { SUBJECT_COLORS } from '../lib/models';
import { computeLeaseLiveElapsedSeconds, isLeaseTerminal } from '../lib/focusLease';
import { NovaMascot } from '../components/NovaMascot';

interface HomePageProps {
  profile: UserProfile;
  analytics: FullProgressAnalytics;
  subjects: StudySubject[];
  topics: StudyTopic[];
  logs: StudyLog[];
  ddays: DDayCountdown[];
  books: StudyBookRecord[];
  activeLease: FocusSessionLease | null;
  localDeviceId: string;
  localFocusSeconds?: number;
  isLocalFocusing?: boolean;
  onStartFocusForSubject: (subjectId: string, subjectName: string) => void;
  onOpenFocus: () => void;
  onOpenPlanner: () => void;
  onOpenStatistics: () => void;
  onToggleTopic: (topicId: string, completed: boolean) => Promise<void>;
  onSaveManualLog: (payload: {
    subjectId: string;
    subjectName: string;
    topicTitle: string;
    studiedMinutes: number;
    distractionMinutes: number;
    focusOutcome: FocusOutcome;
    reflectionNote: string;
  }) => Promise<void>;
  onUpsertBook: (book: Partial<StudyBookRecord> & { title: string }) => Promise<void>;
  onDeleteBook: (bookId: string) => Promise<void>;
}

function daysUntil(todayKey: string, targetKey: string): number {
  const a = new Date(`${todayKey}T00:00:00`).getTime();
  const b = new Date(`${targetKey}T00:00:00`).getTime();
  if (Number.isNaN(a) || Number.isNaN(b)) return 0;
  return Math.round((b - a) / 86_400_000);
}

export function HomePage({
  profile,
  analytics,
  subjects,
  topics,
  logs,
  ddays,
  books,
  activeLease,
  localDeviceId,
  localFocusSeconds = 0,
  isLocalFocusing = false,
  onStartFocusForSubject,
  onOpenFocus,
  onOpenPlanner,
  onOpenStatistics,
  onSaveManualLog,
  onUpsertBook,
  onDeleteBook
}: HomePageProps) {
  const todayKey = todayDateKey();
  const [subTab, setSubTab] = useState<'TIMER' | 'BOOKS'>('TIMER');
  const [manualOpen, setManualOpen] = useState(false);
  const [manualSubjectId, setManualSubjectId] = useState(subjects[0]?.id ?? 'general_focus');
  const [manualTopic, setManualTopic] = useState('');
  const [manualMinutes, setManualMinutes] = useState('45');
  const [savingManual, setSavingManual] = useState(false);

  const [bookTitle, setBookTitle] = useState('');
  const [bookTotalPages, setBookTotalPages] = useState('300');

  const nowMs = Date.now();
  const remoteActiveLease =
    activeLease &&
    !isLeaseTerminal(activeLease) &&
    activeLease.leaseExpiresAt > nowMs &&
    activeLease.ownerDeviceId !== localDeviceId
      ? activeLease
      : null;

  const primaryDDay = useMemo(
    () => ddays.find((d) => d.isPrimary) ?? ddays[0] ?? null,
    [ddays]
  );

  // Sum today's verified seconds per subject (plus active local running seconds if any)
  const todaySecondsBySubject = useMemo(() => {
    const map = new Map<string, number>();
    logs
      .filter((l) => l.dateKey === todayKey && l.source === 'FOCUS_TIMER')
      .forEach((l) => {
        const sec = l.durationSeconds > 0 ? l.durationSeconds : l.studiedMinutes * 60;
        map.set(l.subjectId, (map.get(l.subjectId) ?? 0) + sec);
      });
    return map;
  }, [logs, todayKey]);

  const heroTodaySeconds = analytics.todayVerifiedMinutes * 60 + (isLocalFocusing ? localFocusSeconds : 0);

  async function submitManual(e: React.FormEvent) {
    e.preventDefault();
    const mins = Number(manualMinutes);
    if (Number.isNaN(mins) || mins < 1) return;
    setSavingManual(true);
    try {
      const chosenSub = subjects.find((s) => s.id === manualSubjectId);
      await onSaveManualLog({
        subjectId: chosenSub?.id ?? 'general_focus',
        subjectName: chosenSub?.name ?? 'Self-Logged Study',
        topicTitle: manualTopic.trim(),
        studiedMinutes: mins,
        distractionMinutes: 0,
        focusOutcome: 'COMPLETED',
        reflectionNote: ''
      });
      setManualTopic('');
      setManualOpen(false);
    } finally {
      setSavingManual(false);
    }
  }

  async function handleAddBook(e: React.FormEvent) {
    e.preventDefault();
    if (!bookTitle.trim()) return;
    await onUpsertBook({
      title: bookTitle.trim(),
      totalPages: Math.max(10, Number(bookTotalPages) || 200),
      currentPage: 0,
      subjectId: subjects[0]?.id ?? '',
      subjectName: subjects[0]?.name ?? 'General'
    });
    setBookTitle('');
  }

  return (
    <div className="space-y-5">
      {/* YPT-Inspired Pitch-Black Hero Timer Card */}
      <section className="nova-card border-nova-border p-6">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="inline-flex items-center gap-2 rounded-full border border-nova-border bg-nova-surfaceAlt px-3 py-1 text-xs font-bold text-nova-amber">
            <Flag className="h-3.5 w-3.5" />
            {primaryDDay
              ? `${primaryDDay.title} • D-${Math.max(0, daysUntil(todayKey, primaryDDay.targetDateKey))}`
              : 'Add Exam D-Day in Calendar'}
          </div>
          <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-nova-muted">
            <CalendarDays className="h-3.5 w-3.5" /> {todayKey}
          </span>
        </div>

        <div className="my-6 flex flex-col items-center justify-center text-center">
          <div className="mb-2 flex items-center gap-3">
            <NovaMascot
              mood={isLocalFocusing ? 'STUDYING' : analytics.todayVerifiedMinutes > 0 ? 'FOCUSED' : 'IDLE'}
              size={44}
              reducedMotion={profile.reducedMotionEnabled}
            />
            <span className="text-xs font-bold uppercase tracking-widest text-nova-muted">
              Today&apos;s Verified Focus
            </span>
          </div>
          <p className="font-mono text-5xl font-black tracking-tight text-white sm:text-6xl nova-tnum">
            {formatDurationHms(heroTodaySeconds)}
          </p>
          <p className="mt-2 text-xs text-nova-muted nova-tnum">
            Goal {profile.dailyTargetMinutes}m • Manual Today {analytics.todayManualMinutes}m •{' '}
            {topics.filter((t) => t.completed).length} topics checked
          </p>

          <div className="mt-5 flex flex-wrap justify-center gap-2.5">
            <button type="button" onClick={onOpenFocus} className="nova-btn-primary">
              <Timer className="h-4 w-4" />
              {isLocalFocusing ? 'Return to Fullscreen Timer' : 'Start Fullscreen Focus'}
            </button>
            <button
              type="button"
              onClick={() => setManualOpen((v) => !v)}
              className="nova-btn-secondary"
            >
              <Plus className="h-4 w-4" /> Log Manual Study
            </button>
          </div>
        </div>

        {/* Remote Lease Handoff Strip */}
        {remoteActiveLease && (
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-nova-amber/40 bg-nova-amber/10 px-4 py-3 text-xs">
            <div className="flex items-center gap-2 text-amber-200">
              <AlertCircle className="h-4 w-4 shrink-0 text-nova-amber" />
              <span>
                Active on <strong>{remoteActiveLease.ownerDeviceName}</strong> ({remoteActiveLease.subjectName} •{' '}
                {formatDurationHms(computeLeaseLiveElapsedSeconds(remoteActiveLease, nowMs))})
              </span>
            </div>
            <button
              type="button"
              onClick={onOpenFocus}
              className="font-bold text-nova-amber hover:underline"
            >
              Transfer to Laptop →
            </button>
          </div>
        )}
      </section>

      {/* Manual Study Drawer */}
      {manualOpen && (
        <form onSubmit={submitManual} className="nova-card space-y-3 border-nova-amber/40 p-5">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold text-white">Self-Logged Offline Study</h3>
            <span className="text-[11px] font-semibold text-sky-300">Tracked separately from Focus XP</span>
          </div>
          <div className="grid gap-3 sm:grid-cols-3">
            <select
              value={manualSubjectId}
              onChange={(e) => setManualSubjectId(e.target.value)}
              className="nova-input"
            >
              {subjects.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name}
                </option>
              ))}
              {subjects.length === 0 && <option value="general_focus">General Study</option>}
            </select>
            <input
              type="text"
              value={manualTopic}
              onChange={(e) => setManualTopic(e.target.value)}
              placeholder="Topic / chapter studied..."
              className="nova-input"
            />
            <div className="flex gap-2">
              <input
                type="number"
                min={1}
                max={480}
                value={manualMinutes}
                onChange={(e) => setManualMinutes(e.target.value)}
                className="nova-input"
              />
              <button type="submit" disabled={savingManual} className="nova-btn-primary shrink-0">
                Save
              </button>
            </div>
          </div>
        </form>
      )}

      {/* YPT 4-Tab Bar Under Timer (Timer | Books | Statistics | Planner) */}
      <div className="flex items-center gap-2 border-b border-nova-border pb-2">
        <button
          type="button"
          onClick={() => setSubTab('TIMER')}
          className={`rounded-xl px-4 py-2 text-xs font-bold transition ${
            subTab === 'TIMER'
              ? 'bg-nova-surfaceAlt text-nova-amber ring-1 ring-nova-amber/40'
              : 'text-nova-muted hover:text-white'
          }`}
        >
          Timer ({subjects.length})
        </button>
        <button
          type="button"
          onClick={() => setSubTab('BOOKS')}
          className={`rounded-xl px-4 py-2 text-xs font-bold transition ${
            subTab === 'BOOKS'
              ? 'bg-nova-surfaceAlt text-nova-amber ring-1 ring-nova-amber/40'
              : 'text-nova-muted hover:text-white'
          }`}
        >
          Books ({books.length})
        </button>
        <button
          type="button"
          onClick={onOpenStatistics}
          className="rounded-xl px-4 py-2 text-xs font-bold text-nova-muted transition hover:text-white"
        >
          Statistics →
        </button>
        <button
          type="button"
          onClick={onOpenPlanner}
          className="ml-auto inline-flex items-center gap-1.5 rounded-xl px-3 py-2 text-xs font-bold text-nova-muted transition hover:text-white"
        >
          <Pencil className="h-3.5 w-3.5" /> Edit Subjects
        </button>
      </div>

      {/* Subject Play List vs Books */}
      {subTab === 'TIMER' ? (
        <section className="nova-card divide-y divide-nova-border/70">
          {subjects.map((sub) => {
            const accent = SUBJECT_COLORS[((sub.colorIndex % 6) + 6) % 6];
            const sec = todaySecondsBySubject.get(sub.id) ?? 0;
            return (
              <div
                key={sub.id}
                className="flex items-center justify-between gap-4 px-5 py-3.5 transition hover:bg-nova-surfaceAlt/50"
              >
                <div className="flex items-center gap-3.5">
                  <button
                    type="button"
                    onClick={() => onStartFocusForSubject(sub.id, sub.name)}
                    aria-label={`Start Focus Timer for ${sub.name}`}
                    className="flex h-10 w-10 items-center justify-center rounded-full text-white transition hover:scale-105"
                    style={{ backgroundColor: accent }}
                  >
                    <Play className="h-4 w-4 fill-current" />
                  </button>
                  <div>
                    <p className="text-sm font-bold text-white">{sub.name}</p>
                    <p className="text-xs text-nova-muted">
                      Target: {sub.weeklyTargetHours}h / week
                    </p>
                  </div>
                </div>
                <p className="font-mono text-sm font-bold text-white nova-tnum">
                  {formatDurationHms(sec)}
                </p>
              </div>
            );
          })}
          {subjects.length === 0 && (
            <div className="p-6 text-center text-sm text-nova-muted">
              No subjects added yet. Click <strong>Edit Subjects</strong> to add your syllabus subjects.
            </div>
          )}
        </section>
      ) : (
        <section className="nova-card space-y-4 p-5">
          <form onSubmit={handleAddBook} className="flex flex-wrap gap-2.5">
            <input
              type="text"
              value={bookTitle}
              onChange={(e) => setBookTitle(e.target.value)}
              placeholder="Textbook or Module Title (e.g. Shahjahan Tapan Physics)..."
              className="nova-input flex-1"
              required
            />
            <input
              type="number"
              min={10}
              max={3000}
              value={bookTotalPages}
              onChange={(e) => setBookTotalPages(e.target.value)}
              className="nova-input w-28"
              placeholder="Pages"
            />
            <button type="submit" className="nova-btn-primary">
              <Plus className="h-4 w-4" /> Add Book
            </button>
          </form>

          <div className="space-y-2.5">
            {books.map((book) => {
              const pct = Math.min(100, Math.round((book.currentPage / Math.max(1, book.totalPages)) * 100));
              return (
                <div
                  key={book.id}
                  className="nova-card-subtle flex flex-wrap items-center justify-between gap-3 p-3.5"
                >
                  <div className="flex items-center gap-3">
                    <BookOpen className="h-4 w-4 text-nova-amber" />
                    <div>
                      <p className="text-sm font-bold text-white">{book.title}</p>
                      <p className="text-xs text-nova-muted nova-tnum">
                        Page {book.currentPage} / {book.totalPages} ({pct}%)
                      </p>
                    </div>
                  </div>
                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      onClick={() =>
                        onUpsertBook({
                          ...book,
                          currentPage: Math.min(book.totalPages, book.currentPage + 10)
                        })
                      }
                      className="nova-btn-secondary py-1 text-xs"
                    >
                      +10p
                    </button>
                    <button
                      type="button"
                      onClick={() => onDeleteBook(book.id)}
                      className="rounded-lg p-1.5 text-slate-400 hover:text-rose-300"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>
              );
            })}
            {books.length === 0 && (
              <p className="text-xs text-nova-muted">Add textbooks above to track page progress across Android &amp; Desktop.</p>
            )}
          </div>
        </section>
      )}
    </div>
  );
}
