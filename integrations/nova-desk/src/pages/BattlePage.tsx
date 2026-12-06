import { useMemo, useState } from 'react';
import { Bot, Pause, Play, Plus, RotateCcw, Sparkles, Swords, Trash2 } from 'lucide-react';
import type { FullProgressAnalytics } from '../lib/analytics';
import { formatMinutesCompact } from '../lib/dateUtils';
import type {
  DayOfWeekKey,
  PseudoRivalPreset,
  PseudoRivalProfile,
  ReadingRoomFilter,
  RivalAvatarStyle,
  RivalDifficulty,
  RivalStudyWindow,
  StudyLog,
  StudySubject,
  StudyTopic,
  UserProfile
} from '../lib/models';
import { DAY_LABELS, DAY_OF_WEEK_KEYS } from '../lib/models';
import {
  buildReadingRoomParticipants,
  DIFFICULTY_DEFAULTS,
  PRESET_DEFAULTS,
  WINDOW_HOURS
} from '../lib/pseudoRivalEngine';

interface BattlePageProps {
  profile: UserProfile;
  analytics: FullProgressAnalytics;
  subjects: StudySubject[];
  topics: StudyTopic[];
  logs: StudyLog[];
  rivals: PseudoRivalProfile[];
  isFocusing: boolean;
  activeFocusSubject: string;
  activeFocusElapsedMin: number;
  activeFocusTargetMin: number;
  onSaveRival: (rival: Omit<PseudoRivalProfile, 'userId'>) => Promise<void>;
  onSeedStarters: () => Promise<void>;
  onDeleteRival: (rivalId: string) => Promise<void>;
}

const FILTER_OPTIONS: Array<{ id: ReadingRoomFilter; label: string }> = [
  { id: 'TODAY', label: 'Today' },
  { id: 'THIS_WEEK', label: 'This Week' },
  { id: 'OVERALL', label: 'Overall' },
  { id: 'BY_SUBJECT', label: 'Subject-wise' }
];

export function BattlePage({
  profile,
  analytics,
  subjects,
  topics,
  logs,
  rivals,
  isFocusing,
  activeFocusSubject,
  activeFocusElapsedMin,
  activeFocusTargetMin,
  onSaveRival,
  onSeedStarters,
  onDeleteRival
}: BattlePageProps) {
  const [filter, setFilter] = useState<ReadingRoomFilter>('TODAY');
  const [selectedSubject, setSelectedSubject] = useState(subjects[0]?.name ?? 'Physics');
  const [showForm, setShowForm] = useState(false);

  // Add/Edit form fields
  const [displayName, setDisplayName] = useState('');
  const [nickname, setNickname] = useState('');
  const [preset, setPreset] = useState<PseudoRivalPreset>('THE_CONSISTENT_ONE');
  const [difficulty, setDifficulty] = useState<RivalDifficulty>('COMPETITIVE');
  const [studyWindow, setStudyWindow] = useState<RivalStudyWindow>('MORNING');
  const [subjectsCsv, setSubjectsCsv] = useState('Physics, Chemistry, Higher Math');
  const [restDay, setRestDay] = useState<DayOfWeekKey>('FRI');
  const [goalNote, setGoalNote] = useState('');

  const participants = useMemo(
    () =>
      buildReadingRoomParticipants({
        profile,
        subjects,
        topics,
        logs,
        todayStudiedMinutes: analytics.todayVerifiedMinutes + analytics.todayManualMinutes,
        weekStudiedMinutes: analytics.verifiedStudyMinutesWeek + analytics.manualStudyMinutesWeek,
        currentStreakDays: analytics.currentStreakDays,
        rivals,
        filter,
        selectedSubjectFilter: selectedSubject,
        isUserFocusing: isFocusing,
        activeFocusSubject,
        activeFocusElapsedMin,
        activeFocusTargetMin
      }),
    [
      profile,
      subjects,
      topics,
      logs,
      analytics,
      rivals,
      filter,
      selectedSubject,
      isFocusing,
      activeFocusSubject,
      activeFocusElapsedMin,
      activeFocusTargetMin
    ]
  );

  async function handleCreateRival(e: React.FormEvent) {
    e.preventDefault();
    if (!displayName.trim()) return;
    const pDef = PRESET_DEFAULTS[preset];
    const dDef = DIFFICULTY_DEFAULTS[difficulty];
    await onSaveRival({
      id: `rival_${Date.now()}`,
      displayName: displayName.trim(),
      nickname: nickname.trim() || 'Study Peer',
      avatarStyle: 'VIOLET_COSMOS' as RivalAvatarStyle,
      colorThemeIndex: 4,
      bio: pDef.summary,
      academicLevel: profile.academicLevel || 'HSC',
      examYear: profile.examYear || 2027,
      academicGroup: profile.academicGroup || 'Science',
      subjectsCsv: subjectsCsv.trim() || 'Physics, Chemistry',
      strongSubjectsCsv: '',
      weakSubjectsCsv: '',
      goalNote: goalNote.trim(),
      preset,
      difficulty,
      dailyTargetMinMin: dDef.minMin,
      dailyTargetMaxMin: dDef.maxMin,
      weeklyTargetHours: dDef.weeklyHours,
      preferredStudyWindow: studyWindow,
      sessionMinMinutes: pDef.sessionMin,
      sessionMaxMinutes: pDef.sessionMax,
      breakMinutes: pDef.breakMin,
      dailySessionsMin: 2,
      dailySessionsMax: 5,
      restDayKey: restDay,
      consistencyPercent: dDef.consistency,
      variabilityPercent: 20,
      paused: false,
      archived: false,
      historyResetEpochMs: 0
    });
    setDisplayName('');
    setNickname('');
    setGoalNote('');
    setShowForm(false);
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="flex items-center gap-2 text-2xl font-extrabold text-white">
            <Swords className="h-6 w-6 text-violet-400" />
            Private Study Battle Arena
          </h2>
          <p className="text-sm text-nova-muted">
            Deterministic study simulations sharing identical math with NOVA Mobile.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          {rivals.length === 0 && (
            <button type="button" onClick={onSeedStarters} className="nova-btn-secondary">
              <Sparkles className="h-4 w-4 text-amber-300" /> Load 3 Starter Rivals
            </button>
          )}
          <button
            type="button"
            onClick={() => setShowForm((v) => !v)}
            className="nova-btn-primary"
          >
            <Plus className="h-4 w-4" /> Add Pseudo Rival
          </button>
        </div>
      </div>

      {/* Transparency Banner */}
      <div className="flex items-start gap-3 rounded-xl border border-violet-500/40 bg-violet-500/10 p-3.5 text-xs text-violet-100">
        <Bot className="mt-0.5 h-4 w-4 shrink-0 text-violet-300" />
        <p>
          <strong>AI Simulation Notice:</strong> Competitors marked <em>AI Sim</em> are private
          bounded study pacing simulations (capped at healthy 9h/day max with breaks &amp; rest days).
          They are never mixed into Real User League Rankings.
        </p>
      </div>

      {showForm && (
        <form onSubmit={handleCreateRival} className="nova-card space-y-4 border-violet-500/40 p-5">
          <h3 className="text-base font-bold text-white">Create Custom Pseudo Rival</h3>
          <div className="grid gap-3 sm:grid-cols-3">
            <input
              type="text"
              value={displayName}
              onChange={(e) => setDisplayName(e.target.value)}
              placeholder="Display Name (e.g. Rayhan AI)"
              className="nova-input"
              required
            />
            <input
              type="text"
              value={nickname}
              onChange={(e) => setNickname(e.target.value)}
              placeholder="Nickname (e.g. Early Bird)"
              className="nova-input"
            />
            <input
              type="text"
              value={goalNote}
              onChange={(e) => setGoalNote(e.target.value)}
              placeholder="Goal note (e.g. BUET Target)"
              className="nova-input"
            />
          </div>
          <div className="grid gap-3 sm:grid-cols-3">
            <select
              value={preset}
              onChange={(e) => {
                const next = e.target.value as PseudoRivalPreset;
                setPreset(next);
                setStudyWindow(PRESET_DEFAULTS[next].window);
                setDifficulty(PRESET_DEFAULTS[next].difficulty);
              }}
              className="nova-input"
            >
              {Object.entries(PRESET_DEFAULTS).map(([k, v]) => (
                <option key={k} value={k}>
                  {v.label}
                </option>
              ))}
            </select>
            <select
              value={difficulty}
              onChange={(e) => setDifficulty(e.target.value as RivalDifficulty)}
              className="nova-input"
            >
              {Object.entries(DIFFICULTY_DEFAULTS).map(([k, v]) => (
                <option key={k} value={k}>
                  {v.label} ({v.minMin}–{v.maxMin}m/day)
                </option>
              ))}
            </select>
            <select
              value={studyWindow}
              onChange={(e) => setStudyWindow(e.target.value as RivalStudyWindow)}
              className="nova-input"
            >
              {Object.entries(WINDOW_HOURS).map(([k, v]) => (
                <option key={k} value={k}>
                  {v.label}
                </option>
              ))}
            </select>
          </div>
          <div className="grid gap-3 sm:grid-cols-3">
            <input
              type="text"
              value={subjectsCsv}
              onChange={(e) => setSubjectsCsv(e.target.value)}
              placeholder="Subjects CSV"
              className="nova-input sm:col-span-2"
            />
            <select
              value={restDay}
              onChange={(e) => setRestDay(e.target.value as DayOfWeekKey)}
              className="nova-input"
            >
              {DAY_OF_WEEK_KEYS.map((d) => (
                <option key={d} value={d}>
                  Rest Day: {DAY_LABELS[d]}
                </option>
              ))}
            </select>
          </div>
          <button type="submit" className="nova-btn-primary">
            Save Pseudo Rival
          </button>
        </form>
      )}

      {/* Filter Bar */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap gap-2">
          {FILTER_OPTIONS.map((opt) => (
            <button
              key={opt.id}
              type="button"
              onClick={() => setFilter(opt.id)}
              className={`rounded-xl px-3.5 py-2 text-xs font-bold ${
                filter === opt.id
                  ? 'bg-violet-500 text-white'
                  : 'bg-nova-surfaceAlt text-nova-muted hover:text-white'
              }`}
            >
              {opt.label}
            </button>
          ))}
        </div>
        {filter === 'BY_SUBJECT' && (
          <input
            type="text"
            value={selectedSubject}
            onChange={(e) => setSelectedSubject(e.target.value)}
            placeholder="Filter subject name..."
            className="nova-input max-w-xs"
          />
        )}
      </div>

      {/* Live Standings */}
      <div className="space-y-3">
        {participants.map((p) => {
          const rivalModel = p.isPseudoRival ? rivals.find((r) => r.id === p.id) : undefined;
          return (
            <div
              key={p.id}
              className={`nova-card flex flex-col gap-3 p-4 sm:flex-row sm:items-center sm:justify-between ${
                p.isCurrentUser ? 'border-emerald-500/50 bg-emerald-500/5' : ''
              }`}
            >
              <div className="flex items-center gap-4">
                <div
                  className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-xl text-sm font-black ${
                    p.rank === 1
                      ? 'bg-amber-500/20 text-amber-300'
                      : 'bg-nova-surfaceAlt text-slate-200'
                  }`}
                >
                  #{p.rank}
                </div>
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-bold text-white">{p.displayName}</span>
                    <span
                      className={`rounded-full px-2 py-0.5 text-[10px] font-bold ${
                        p.isPseudoRival
                          ? 'bg-violet-500/20 text-violet-200'
                          : 'bg-emerald-500/20 text-emerald-200'
                      }`}
                    >
                      {p.isPseudoRival ? 'AI Sim' : 'Real You'}
                    </span>
                    <span
                      className={`rounded-full px-2 py-0.5 text-[10px] font-semibold ${
                        p.status === 'STUDYING'
                          ? 'bg-sky-500/20 text-sky-200'
                          : p.status === 'ON_BREAK'
                          ? 'bg-amber-500/20 text-amber-200'
                          : 'bg-slate-700 text-slate-300'
                      }`}
                    >
                      {p.status.replace('_', ' ')}
                    </span>
                  </div>
                  <p className="mt-0.5 text-xs text-nova-muted">
                    {p.activeSubject} • {p.sessionElapsedMin}/{p.sessionTargetMin}m block •{' '}
                    {p.streakDays}d streak
                  </p>
                </div>
              </div>

              <div className="flex items-center justify-between gap-4 sm:justify-end">
                <div className="text-right">
                  <p className="text-base font-extrabold text-white">
                    {formatMinutesCompact(p.periodStudiedMinutes)}
                  </p>
                  <p className="text-xs font-semibold text-indigo-300">{p.scorePoints} pts</p>
                </div>
                {rivalModel && (
                  <div className="flex items-center gap-1">
                    <button
                      type="button"
                      title={rivalModel.paused ? 'Resume' : 'Pause'}
                      onClick={() => onSaveRival({ ...rivalModel, paused: !rivalModel.paused })}
                      className="rounded-lg p-2 text-nova-muted hover:bg-nova-surfaceAlt hover:text-white"
                    >
                      {rivalModel.paused ? <Play className="h-4 w-4" /> : <Pause className="h-4 w-4" />}
                    </button>
                    <button
                      type="button"
                      title="Reset Simulation History"
                      onClick={() =>
                        onSaveRival({ ...rivalModel, historyResetEpochMs: Date.now() })
                      }
                      className="rounded-lg p-2 text-nova-muted hover:bg-nova-surfaceAlt hover:text-white"
                    >
                      <RotateCcw className="h-4 w-4" />
                    </button>
                    <button
                      type="button"
                      title="Delete Rival"
                      onClick={() => onDeleteRival(rivalModel.id)}
                      className="rounded-lg p-2 text-nova-muted hover:bg-rose-500/15 hover:text-rose-300"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                )}
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}
