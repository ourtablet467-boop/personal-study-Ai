import { useState } from 'react';
import {
  Activity,
  AlertCircle,
  BookCheck,
  CheckCircle2,
  Clock,
  Eye,
  Flame,
  Plus,
  Timer,
  TrendingDown,
  TrendingUp
} from 'lucide-react';
import type { FullProgressAnalytics } from '../lib/analytics';
import { dayKeyToday, formatDurationHms, formatMinutesCompact, todayDateKey } from '../lib/dateUtils';
import type {
  FocusOutcome,
  FocusSessionLease,
  StudySubject,
  StudyTopic,
  UserProfile
} from '../lib/models';
import { computeLeaseLiveElapsedSeconds, isLeaseTerminal } from '../lib/focusLease';
import { NovaMascot } from '../components/NovaMascot';

interface HomePageProps {
  profile: UserProfile;
  analytics: FullProgressAnalytics;
  subjects: StudySubject[];
  topics: StudyTopic[];
  activeLease: FocusSessionLease | null;
  localDeviceId: string;
  onStartFocus: () => void;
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
}

export function HomePage({
  profile,
  analytics,
  subjects,
  topics,
  activeLease,
  localDeviceId,
  onStartFocus,
  onToggleTopic,
  onSaveManualLog
}: HomePageProps) {
  const todayDay = dayKeyToday();
  const todayTopics = topics.filter((t) => t.dayOfWeek === todayDay);
  const completedTodayTopics = todayTopics.filter((t) => t.completed).length;

  const [manualOpen, setManualOpen] = useState(false);
  const [manualSubjectId, setManualSubjectId] = useState(subjects[0]?.id ?? 'general_focus');
  const [manualTopic, setManualTopic] = useState('');
  const [manualMinutes, setManualMinutes] = useState('45');
  const [manualNote, setManualNote] = useState('');
  const [savingManual, setSavingManual] = useState(false);
  const [tappedMood, setTappedMood] = useState<'HAPPY' | 'CURIOUS' | 'MOTIVATING' | null>(null);

  const nowMs = Date.now();
  const remoteActiveLease =
    activeLease &&
    !isLeaseTerminal(activeLease) &&
    activeLease.leaseExpiresAt > nowMs &&
    activeLease.ownerDeviceId !== localDeviceId
      ? activeLease
      : null;

  const maxChartMin = Math.max(
    profile.dailyTargetMinutes,
    ...analytics.thirtyDayPoints.map((p) => p.verifiedFocusMinutes + p.manualMinutes),
    60
  );

  const dailyPct = Math.min(
    100,
    Math.round((analytics.todayVerifiedMinutes / Math.max(15, profile.dailyTargetMinutes)) * 100)
  );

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
        reflectionNote: manualNote.trim()
      });
      setManualTopic('');
      setManualNote('');
      setManualOpen(false);
    } finally {
      setSavingManual(false);
    }
  }

  return (
    <div className="space-y-6">
      {/* Top Hero */}
      <section className="nova-card p-5 sm:p-6">
        <div className="flex flex-col gap-5 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-start gap-4">
            <NovaMascot
              mood={
                tappedMood ??
                (analytics.todayVerifiedMinutes >= profile.dailyTargetMinutes
                  ? 'CELEBRATING'
                  : analytics.todayVerifiedMinutes > 0
                  ? 'STUDYING'
                  : 'FOCUSED')
              }
              size={70}
              reducedMotion={profile.reducedMotionEnabled}
              className="shrink-0"
              onClick={() => {
                const cycle: Array<'HAPPY' | 'CURIOUS' | 'MOTIVATING'> = ['HAPPY', 'CURIOUS', 'MOTIVATING'];
                const next = tappedMood
                  ? cycle[(cycle.indexOf(tappedMood) + 1) % cycle.length]
                  : 'HAPPY';
                setTappedMood(next);
              }}
            />
            <div>
              <p className="text-xs font-semibold uppercase tracking-wider text-indigo-300">
                {todayDateKey()} • {profile.academicLevel} {profile.examYear}
              </p>
              <h2 className="mt-1 text-2xl font-extrabold text-white">
                Welcome back, {profile.displayName}
              </h2>
              <p className="mt-1 text-sm text-nova-muted">
                {profile.mainAcademicTarget
                  ? `Goal: ${profile.mainAcademicTarget}`
                  : 'Complete a verified Focus Timer sprint to build streak & league XP.'}
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            <button type="button" onClick={onStartFocus} className="nova-btn-primary">
              <Timer className="h-4 w-4" />
              {remoteActiveLease ? 'View Active Session' : 'Start Focus Sprint'}
            </button>
            <button
              type="button"
              onClick={() => setManualOpen((v) => !v)}
              className="nova-btn-secondary"
            >
              <Plus className="h-4 w-4" />
              Log Manual Study
            </button>
          </div>
        </div>

        {/* Remote Lease Banner */}
        {remoteActiveLease && (
          <div className="mt-4 flex flex-wrap items-center justify-between gap-3 rounded-xl border border-amber-500/40 bg-amber-500/10 px-4 py-3 text-xs">
            <div className="flex items-center gap-2 text-amber-200">
              <AlertCircle className="h-4 w-4 shrink-0 text-amber-300" />
              <span>
                Focus session active on <strong>{remoteActiveLease.ownerDeviceName}</strong> (
                {remoteActiveLease.ownerPlatform}) • {remoteActiveLease.subjectName} •{' '}
                {formatDurationHms(computeLeaseLiveElapsedSeconds(remoteActiveLease, nowMs))}
              </span>
            </div>
            <button
              type="button"
              onClick={onStartFocus}
              className="font-bold text-indigo-300 hover:text-indigo-200"
            >
              Transfer to NOVA Desk →
            </button>
          </div>
        )}

        {/* Daily Target Bar */}
        <div className="mt-5 space-y-1.5">
          <div className="flex items-center justify-between text-xs">
            <span className="font-semibold text-slate-200">
              Today&apos;s Verified Goal Progress ({dailyPct}%)
            </span>
            <span className="text-nova-muted">
              {analytics.todayVerifiedMinutes}m verified / {profile.dailyTargetMinutes}m goal
            </span>
          </div>
          <div className="h-2.5 overflow-hidden rounded-full bg-nova-bg">
            <div
              className="h-full rounded-full bg-gradient-to-r from-indigo-500 to-emerald-400 transition-all"
              style={{ width: `${dailyPct}%` }}
            />
          </div>
        </div>
      </section>

      {/* Optional Manual Log Drawer */}
      {manualOpen && (
        <form onSubmit={submitManual} className="nova-card space-y-4 border-indigo-500/40 p-5">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-bold text-white">
              Add Self-Logged Offline Study (Books / Coaching)
            </h3>
            <span className="rounded-full bg-sky-500/15 px-2.5 py-0.5 text-[11px] font-semibold text-sky-300">
              Tracked separately from Verified Timer XP
            </span>
          </div>
          <div className="grid gap-3 sm:grid-cols-3">
            <div>
              <label className="mb-1 block text-xs font-medium text-nova-muted">Subject</label>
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
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium text-nova-muted">Topic</label>
              <input
                type="text"
                value={manualTopic}
                onChange={(e) => setManualTopic(e.target.value)}
                placeholder="e.g. Thermodynamics Sheet"
                className="nova-input"
              />
            </div>
            <div>
              <label className="mb-1 block text-xs font-medium text-nova-muted">Minutes</label>
              <input
                type="number"
                min={1}
                max={480}
                value={manualMinutes}
                onChange={(e) => setManualMinutes(e.target.value)}
                className="nova-input"
              />
            </div>
          </div>
          <div className="flex items-center justify-between gap-3">
            <input
              type="text"
              value={manualNote}
              onChange={(e) => setManualNote(e.target.value)}
              placeholder="Optional reflection note..."
              className="nova-input"
            />
            <button type="submit" disabled={savingManual} className="nova-btn-primary shrink-0">
              {savingManual ? 'Saving...' : 'Save Log'}
            </button>
          </div>
        </form>
      )}

      {/* Strict Separation of Truth Tiers (4 Cards) */}
      <section className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <div className="nova-card p-4">
          <div className="flex items-center justify-between text-xs text-emerald-300">
            <span className="font-semibold">Verified Focus (Week)</span>
            <CheckCircle2 className="h-4 w-4" />
          </div>
          <p className="mt-2 text-2xl font-extrabold text-white">
            {formatMinutesCompact(analytics.verifiedStudyMinutesWeek)}
          </p>
          <p className="mt-1 text-[11px] text-nova-muted">
            Today: {analytics.todayVerifiedMinutes}m • Grants streak &amp; XP
          </p>
        </div>

        <div className="nova-card p-4">
          <div className="flex items-center justify-between text-xs text-sky-300">
            <span className="font-semibold">Manual Study (Week)</span>
            <Clock className="h-4 w-4" />
          </div>
          <p className="mt-2 text-2xl font-extrabold text-white">
            {formatMinutesCompact(analytics.manualStudyMinutesWeek)}
          </p>
          <p className="mt-1 text-[11px] text-nova-muted">
            Today: {analytics.todayManualMinutes}m • Self-reported
          </p>
        </div>

        <div className="nova-card p-4">
          <div className="flex items-center justify-between text-xs text-indigo-300">
            <span className="font-semibold">Observed Study Signals</span>
            <Eye className="h-4 w-4" />
          </div>
          <p className="mt-2 text-2xl font-extrabold text-white">
            {formatMinutesCompact(analytics.observedStudyMinutesWeek)}
          </p>
          <p className="mt-1 text-[11px] text-nova-muted">
            Deduped desktop + browser telemetry (non-XP)
          </p>
        </div>

        <div className="nova-card p-4">
          <div className="flex items-center justify-between text-xs text-rose-300">
            <span className="font-semibold">Distraction Time (Week)</span>
            <Activity className="h-4 w-4" />
          </div>
          <p className="mt-2 text-2xl font-extrabold text-white">
            {formatMinutesCompact(analytics.deviceDistractionMinutesWeek)}
          </p>
          <p className="mt-1 text-[11px] text-nova-muted">
            Today: {analytics.todayDistractionMinutes}m across paired devices
          </p>
        </div>
      </section>

      {/* 30-Day Consistency Chart + Trend Insights */}
      <section className="grid gap-4 lg:grid-cols-3">
        <div className="nova-card p-5 lg:col-span-2">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <h3 className="text-base font-bold text-white">30-Day Study Momentum</h3>
              <p className="text-xs text-nova-muted">
                Emerald = Verified Focus • Sky = Manual • Dashed = Daily Goal ({profile.dailyTargetMinutes}m)
              </p>
            </div>
            <span
              className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-xs font-semibold ${
                analytics.trendDirection === 'IMPROVING'
                  ? 'bg-emerald-500/15 text-emerald-300'
                  : analytics.trendDirection === 'SLIPPING'
                  ? 'bg-rose-500/15 text-rose-300'
                  : 'bg-slate-700 text-slate-200'
              }`}
            >
              {analytics.trendDirection === 'SLIPPING' ? (
                <TrendingDown className="h-3.5 w-3.5" />
              ) : (
                <TrendingUp className="h-3.5 w-3.5" />
              )}
              {analytics.trendDirection.replace('_', ' ')} ({analytics.weeklyDeltaPercent >= 0 ? '+' : ''}
              {analytics.weeklyDeltaPercent}% vs prior 7d)
            </span>
          </div>

          <div className="mt-5 flex h-40 items-end gap-1 border-b border-nova-border pb-1">
            {analytics.thirtyDayPoints.map((pt) => {
              const verifiedH = Math.round((pt.verifiedFocusMinutes / maxChartMin) * 100);
              const manualH = Math.round((pt.manualMinutes / maxChartMin) * 100);
              return (
                <div
                  key={pt.dateKey}
                  className="group relative flex h-full flex-1 flex-col justify-end"
                  title={`${pt.dateKey}: ${pt.verifiedFocusMinutes}m verified, ${pt.manualMinutes}m manual`}
                >
                  <div className="flex w-full flex-col justify-end gap-[1px]">
                    {pt.manualMinutes > 0 && (
                      <div
                        className="w-full rounded-t-sm bg-sky-400/80"
                        style={{ height: `${Math.max(3, manualH * 1.35)}px` }}
                      />
                    )}
                    {pt.verifiedFocusMinutes > 0 ? (
                      <div
                        className="w-full rounded-t-sm bg-emerald-400"
                        style={{ height: `${Math.max(4, verifiedH * 1.35)}px` }}
                      />
                    ) : pt.manualMinutes === 0 ? (
                      <div className="h-[3px] w-full rounded bg-slate-700/70" />
                    ) : null}
                  </div>
                </div>
              );
            })}
          </div>
          <div className="mt-2 flex justify-between text-[11px] text-nova-muted">
            <span>{analytics.thirtyDayPoints[0]?.shortDateLabel}</span>
            <span>7d Target Consistency: {analytics.consistency7DayPercent}%</span>
            <span>30d Consistency: {analytics.consistency30DayPercent}%</span>
            <span>Today</span>
          </div>
        </div>

        {/* Today's Planned Topics + Subject Deficits */}
        <div className="nova-card flex flex-col justify-between p-5">
          <div>
            <div className="flex items-center justify-between">
              <h3 className="flex items-center gap-2 text-base font-bold text-white">
                <BookCheck className="h-4 w-4 text-indigo-300" />
                Today&apos;s Topics ({completedTodayTopics}/{todayTopics.length})
              </h3>
            </div>
            <div className="mt-3 max-h-48 space-y-2 overflow-y-auto pr-1">
              {todayTopics.map((topic) => (
                <label
                  key={topic.id}
                  className="flex cursor-pointer items-start gap-2.5 rounded-xl bg-nova-surfaceAlt/60 p-2.5 text-xs hover:bg-nova-surfaceAlt"
                >
                  <input
                    type="checkbox"
                    checked={topic.completed}
                    onChange={(e) => onToggleTopic(topic.id, e.target.checked)}
                    className="mt-0.5 h-4 w-4 rounded border-nova-border accent-indigo-500"
                  />
                  <div className="min-w-0 flex-1">
                    <p
                      className={`font-medium ${
                        topic.completed ? 'text-nova-muted line-through' : 'text-slate-100'
                      }`}
                    >
                      {topic.topicTitle}
                    </p>
                    <p className="text-[11px] text-nova-muted">
                      {subjects.find((s) => s.id === topic.subjectId)?.name ?? 'Subject'} •{' '}
                      {topic.estimatedMinutes}m
                    </p>
                  </div>
                </label>
              ))}
              {todayTopics.length === 0 && (
                <p className="rounded-xl bg-nova-surfaceAlt/40 p-3 text-xs text-nova-muted">
                  No topics scheduled for {todayDay}. Add topics or paste your plan in the Planner
                  tab.
                </p>
              )}
            </div>
          </div>

          {analytics.laggingSubjects.length > 0 && (
            <div className="mt-4 rounded-xl border border-amber-500/30 bg-amber-500/10 p-3 text-xs">
              <p className="flex items-center gap-1.5 font-semibold text-amber-200">
                <Flame className="h-3.5 w-3.5" /> Lagging Behind Weekly Pace
              </p>
              <p className="mt-1 text-amber-100/80">
                {analytics.laggingSubjects[0].subjectName}: {analytics.laggingSubjects[0].deficitMinutes}m
                behind pace
              </p>
            </div>
          )}
        </div>
      </section>
    </div>
  );
}
