import { useEffect, useMemo, useState } from 'react';
import {
  Archive,
  ArchiveRestore,
  Award,
  Bot,
  Flame,
  Lightbulb,
  Pause,
  Pencil,
  Play,
  Plus,
  RotateCcw,
  Sparkles,
  Swords,
  Trash2,
  X
} from 'lucide-react';
import type { FullProgressAnalytics } from '../lib/analytics';
import { formatDurationHms } from '../lib/dateUtils';
import type {
  DayOfWeekKey,
  PseudoRivalPreset,
  PseudoRivalProfile,
  PseudoRivalStatus,
  ReadingRoomFilter,
  RivalAvatarStyle,
  RivalDifficulty,
  RivalStudyWindow,
  StudyChallengeItem,
  StudyLog,
  StudySubject,
  StudyTopic,
  UserProfile
} from '../lib/models';
import {
  DAY_LABELS,
  DAY_OF_WEEK_KEYS,
  LEADERBOARD_TIERS,
  SUBJECT_COLORS,
  tierForXp
} from '../lib/models';
import {
  buildReadingRoomParticipants,
  DIFFICULTY_DEFAULTS,
  MAX_HEALTHY_DAILY_MINUTES,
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
  challenges?: StudyChallengeItem[];
  isFocusing: boolean;
  activeFocusSubject: string;
  activeFocusElapsedMin: number;
  activeFocusElapsedSec?: number;
  activeFocusTargetMin: number;
  onSaveRival: (rival: Omit<PseudoRivalProfile, 'userId'>) => Promise<void>;
  onSeedStarters: () => Promise<void>;
  onDeleteRival: (rivalId: string) => Promise<void>;
  onUpsertChallenge?: (c: Partial<StudyChallengeItem> & { title: string }) => Promise<void>;
}

const FILTER_OPTIONS: Array<{ id: ReadingRoomFilter; label: string }> = [
  { id: 'TODAY', label: 'Today' },
  { id: 'THIS_WEEK', label: 'This Week' },
  { id: 'OVERALL', label: 'Overall' },
  { id: 'BY_SUBJECT', label: 'Subject-wise' }
];

const AVATAR_STYLES: Array<{ id: RivalAvatarStyle; label: string }> = [
  { id: 'CYBER_OWL', label: 'Cyber Owl' },
  { id: 'EMERALD_SCHOLAR', label: 'Emerald Scholar' },
  { id: 'SKY_NAVIGATOR', label: 'Sky Navigator' },
  { id: 'AMBER_LANTERN', label: 'Amber Lantern' },
  { id: 'VIOLET_COSMOS', label: 'Violet Cosmos' },
  { id: 'CORAL_SPRINTER', label: 'Coral Sprinter' }
];

const THEME_SWATCH_LABELS = ['Emerald', 'Sky', 'Amber', 'Coral', 'Violet', 'Teal'];

function RivalAvatarBadge({
  style,
  themeIndex,
  status
}: {
  style: RivalAvatarStyle;
  themeIndex: number;
  status: PseudoRivalStatus;
}) {
  const accent = SUBJECT_COLORS[((themeIndex % 6) + 6) % 6];
  return (
    <div
      className="relative flex h-12 w-12 shrink-0 items-center justify-center rounded-full border-2 bg-nova-surfaceAlt"
      style={{ borderColor: accent }}
    >
      <svg width="32" height="32" viewBox="0 0 36 36" fill="none" aria-hidden="true">
        <circle cx="18" cy="18" r="15" fill={accent} fillOpacity="0.22" />
        {style === 'CYBER_OWL' && (
          <>
            <path d="M9 14 L12 8 L16 12 H20 L24 8 L27 14 V24 C27 28 23 30 18 30 C13 30 9 28 9 24 Z" fill={accent} />
            <circle cx="14.5" cy="17" r="2.2" fill="#FFFFFF" />
            <circle cx="21.5" cy="17" r="2.2" fill="#FFFFFF" />
          </>
        )}
        {style === 'AMBER_LANTERN' && (
          <>
            <path d="M18 7 V11" stroke={accent} strokeWidth="2.5" strokeLinecap="round" />
            <rect x="12" y="12" width="12" height="15" rx="4" fill={accent} />
            <circle cx="18" cy="19.5" r="3" fill="#FEF08A" />
          </>
        )}
        {style === 'SKY_NAVIGATOR' && (
          <>
            <circle cx="18" cy="18" r="9.5" fill={accent} />
            <path d="M12 22 L24 14 L19.5 22 L12 22 Z" fill="#FFFFFF" />
          </>
        )}
        {(style === 'EMERALD_SCHOLAR' || style === 'VIOLET_COSMOS' || style === 'CORAL_SPRINTER') && (
          <>
            <circle cx="18" cy="18" r="9.5" fill={accent} />
            <path d="M12 19 L18 14 L24 19 L18 24 Z" fill="#FFFFFF" fillOpacity="0.88" />
          </>
        )}
      </svg>
      {status === 'STUDYING' && (
        <span
          title="Currently in study block"
          className="absolute -bottom-0.5 -right-0.5 h-3.5 w-3.5 rounded-full border-2 border-nova-surface bg-emerald-400"
        />
      )}
    </div>
  );
}

interface RivalDraftState {
  id: string | null;
  displayName: string;
  nickname: string;
  goalNote: string;
  academicLevel: string;
  examYear: number;
  academicGroup: string;
  subjectsCsv: string;
  strongSubjectsCsv: string;
  weakSubjectsCsv: string;
  bio: string;
  preset: PseudoRivalPreset;
  difficulty: RivalDifficulty;
  preferredStudyWindow: RivalStudyWindow;
  avatarStyle: RivalAvatarStyle;
  colorThemeIndex: number;
  restDayKey: DayOfWeekKey;
  dailyTargetMinMin: number;
  dailyTargetMaxMin: number;
  weeklyTargetHours: number;
  sessionMinMinutes: number;
  sessionMaxMinutes: number;
  breakMinutes: number;
  consistencyPercent: number;
  variabilityPercent: number;
  paused: boolean;
  archived: boolean;
  historyResetEpochMs: number;
}

function createDraftFromProfile(
  profile: UserProfile,
  existing: PseudoRivalProfile | null
): RivalDraftState {
  if (existing) {
    return {
      id: existing.id,
      displayName: existing.displayName,
      nickname: existing.nickname,
      goalNote: existing.goalNote,
      academicLevel: existing.academicLevel || 'HSC',
      examYear: existing.examYear || 2027,
      academicGroup: existing.academicGroup || 'Science',
      subjectsCsv: existing.subjectsCsv,
      strongSubjectsCsv: existing.strongSubjectsCsv,
      weakSubjectsCsv: existing.weakSubjectsCsv,
      bio: existing.bio,
      preset: existing.preset,
      difficulty: existing.difficulty,
      preferredStudyWindow: existing.preferredStudyWindow,
      avatarStyle: existing.avatarStyle,
      colorThemeIndex: existing.colorThemeIndex,
      restDayKey: existing.restDayKey,
      dailyTargetMinMin: existing.dailyTargetMinMin,
      dailyTargetMaxMin: Math.min(MAX_HEALTHY_DAILY_MINUTES, existing.dailyTargetMaxMin),
      weeklyTargetHours: existing.weeklyTargetHours,
      sessionMinMinutes: existing.sessionMinMinutes,
      sessionMaxMinutes: existing.sessionMaxMinutes,
      breakMinutes: existing.breakMinutes,
      consistencyPercent: existing.consistencyPercent,
      variabilityPercent: existing.variabilityPercent,
      paused: existing.paused,
      archived: existing.archived,
      historyResetEpochMs: existing.historyResetEpochMs
    };
  }
  const preset: PseudoRivalPreset = 'THE_CONSISTENT_ONE';
  const difficulty: RivalDifficulty = 'COMPETITIVE';
  const pDef = PRESET_DEFAULTS[preset];
  const dDef = DIFFICULTY_DEFAULTS[difficulty];
  return {
    id: null,
    displayName: '',
    nickname: '',
    goalNote: '',
    academicLevel: profile.academicLevel || 'HSC',
    examYear: profile.examYear || 2027,
    academicGroup: profile.academicGroup || 'Science',
    subjectsCsv: 'Physics, Chemistry, Higher Math, Biology',
    strongSubjectsCsv: 'Physics',
    weakSubjectsCsv: 'Organic Chemistry',
    bio: pDef.summary,
    preset,
    difficulty,
    preferredStudyWindow: pDef.window,
    avatarStyle: 'VIOLET_COSMOS',
    colorThemeIndex: 4,
    restDayKey: 'FRI',
    dailyTargetMinMin: dDef.minMin,
    dailyTargetMaxMin: dDef.maxMin,
    weeklyTargetHours: dDef.weeklyHours,
    sessionMinMinutes: pDef.sessionMin,
    sessionMaxMinutes: pDef.sessionMax,
    breakMinutes: pDef.breakMin,
    consistencyPercent: dDef.consistency,
    variabilityPercent: 20,
    paused: false,
    archived: false,
    historyResetEpochMs: 0
  };
}

export function BattlePage({
  profile,
  analytics,
  subjects,
  topics,
  logs,
  rivals,
  challenges = [],
  isFocusing,
  activeFocusSubject,
  activeFocusElapsedMin,
  activeFocusElapsedSec = 0,
  activeFocusTargetMin,
  onSaveRival,
  onSeedStarters,
  onDeleteRival,
  onUpsertChallenge
}: BattlePageProps) {
  const [battleSubTab, setBattleSubTab] = useState<'ROOM' | 'CHALLENGES' | 'RANKINGS'>('ROOM');
  const [filter, setFilter] = useState<ReadingRoomFilter>('TODAY');
  const [selectedSubject, setSelectedSubject] = useState(subjects[0]?.name ?? 'Physics');
  const [showArchived, setShowArchived] = useState(false);
  const [formOpen, setFormOpen] = useState(false);
  const [draft, setDraft] = useState<RivalDraftState>(() => createDraftFromProfile(profile, null));
  const [saving, setSaving] = useState(false);
  const [tickSec, setTickSec] = useState(() => Math.floor(Date.now() / 1000));
  const [newChallengeTitle, setNewChallengeTitle] = useState('');

  useEffect(() => {
    const t = window.setInterval(() => {
      setTickSec(Math.floor(Date.now() / 1000));
    }, 1000);
    return () => window.clearInterval(t);
  }, []);

  const activeRivals = useMemo(() => rivals.filter((r) => !r.archived), [rivals]);
  const archivedRivals = useMemo(() => rivals.filter((r) => r.archived), [rivals]);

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
        rivals: activeRivals,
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
      activeRivals,
      filter,
      selectedSubject,
      isFocusing,
      activeFocusSubject,
      activeFocusElapsedMin,
      activeFocusTargetMin
    ]
  );

  function openCreateModal() {
    setDraft(createDraftFromProfile(profile, null));
    setFormOpen(true);
  }

  function openEditModal(rival: PseudoRivalProfile) {
    setDraft(createDraftFromProfile(profile, rival));
    setFormOpen(true);
  }

  async function handleSaveDraft(e: React.FormEvent) {
    e.preventDefault();
    const cleanName = draft.displayName.trim();
    if (!cleanName) return;
    setSaving(true);
    try {
      const safeMin = Math.max(30, Math.min(420, draft.dailyTargetMinMin));
      const safeMax = Math.max(safeMin, Math.min(MAX_HEALTHY_DAILY_MINUTES, draft.dailyTargetMaxMin));
      const safeSessMin = Math.max(20, Math.min(90, draft.sessionMinMinutes));
      const safeSessMax = Math.max(safeSessMin, Math.min(95, draft.sessionMaxMinutes));
      await onSaveRival({
        id: draft.id ?? `rival_${Date.now()}`,
        displayName: cleanName,
        nickname: draft.nickname.trim() || 'Study Peer',
        avatarStyle: draft.avatarStyle,
        colorThemeIndex: draft.colorThemeIndex,
        bio: draft.bio.trim(),
        academicLevel: draft.academicLevel.trim() || 'HSC',
        examYear: Math.max(2025, Math.min(2035, Number(draft.examYear) || 2027)),
        academicGroup: draft.academicGroup.trim() || 'Science',
        subjectsCsv: draft.subjectsCsv.trim() || 'Physics, Chemistry',
        strongSubjectsCsv: draft.strongSubjectsCsv.trim(),
        weakSubjectsCsv: draft.weakSubjectsCsv.trim(),
        goalNote: draft.goalNote.trim(),
        preset: draft.preset,
        difficulty: draft.difficulty,
        dailyTargetMinMin: safeMin,
        dailyTargetMaxMin: safeMax,
        weeklyTargetHours: Math.max(1, Math.min(56, draft.weeklyTargetHours)),
        preferredStudyWindow: draft.preferredStudyWindow,
        sessionMinMinutes: safeSessMin,
        sessionMaxMinutes: safeSessMax,
        breakMinutes: Math.max(5, Math.min(20, draft.breakMinutes)),
        dailySessionsMin: 2,
        dailySessionsMax: 5,
        restDayKey: draft.restDayKey,
        consistencyPercent: Math.max(20, Math.min(96, draft.consistencyPercent)),
        variabilityPercent: Math.max(0, Math.min(45, draft.variabilityPercent)),
        paused: draft.paused,
        archived: draft.archived,
        historyResetEpochMs: draft.historyResetEpochMs
      });
      setFormOpen(false);
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="flex items-center gap-2 text-2xl font-extrabold text-white">
            <Swords className="h-6 w-6 text-nova-amber" />
            Study Battle &amp; Live Reading Room
          </h2>
          <p className="text-sm text-nova-muted">
            Co-study desk simulation &amp; challenges synced with NOVA Android. Never merged with
            personal Statistics.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          {rivals.length === 0 && (
            <button type="button" onClick={onSeedStarters} className="nova-btn-secondary">
              <Sparkles className="h-4 w-4 text-nova-amber" /> Load 3 Starter Rivals
            </button>
          )}
          <button type="button" onClick={openCreateModal} className="nova-btn-primary">
            <Plus className="h-4 w-4" /> Add Pseudo Rival
          </button>
        </div>
      </div>

      {/* YPT-Style Battle Subtabs: Reading Room | Challenges | Rankings */}
      <div className="flex flex-wrap gap-2 border-b border-nova-border pb-2">
        {(
          [
            { id: 'ROOM', label: `Reading Room (${participants.filter((p) => p.status === 'STUDYING').length} Studying)` },
            { id: 'CHALLENGES', label: `Challenges (${challenges.length})` },
            { id: 'RANKINGS', label: 'League Standings' }
          ] as const
        ).map((st) => (
          <button
            key={st.id}
            type="button"
            onClick={() => setBattleSubTab(st.id)}
            className={`rounded-xl px-4 py-2 text-xs font-bold transition ${
              battleSubTab === st.id
                ? 'bg-nova-amber text-[#140B03]'
                : 'bg-nova-surfaceAlt text-nova-muted hover:text-white'
            }`}
          >
            {st.label}
          </button>
        ))}
      </div>

      {/* Transparency Banner */}
      <div className="flex items-start gap-3 rounded-xl border border-nova-border bg-nova-surface p-3.5 text-xs text-slate-200">
        <Bot className="mt-0.5 h-4 w-4 shrink-0 text-nova-amber" />
        <p>
          <strong>AI Simulation Notice:</strong> Competitors marked <em>AI Sim</em> are private
          bounded study pacing simulations (capped at healthy 9h/day max with breaks &amp; weekly
          rest days). Never mixed into Real User League Rankings.
        </p>
      </div>

      {/* Full Create/Edit Rival Form */}
      {formOpen && (
        <form onSubmit={handleSaveDraft} className="nova-card space-y-4 border-violet-500/50 p-5">
          <div className="flex items-center justify-between">
            <h3 className="text-base font-extrabold text-white">
              {draft.id ? `Edit Pseudo Rival • ${draft.displayName}` : 'Create Custom Pseudo Rival'}
            </h3>
            <button
              type="button"
              onClick={() => setFormOpen(false)}
              className="rounded-lg p-1.5 text-nova-muted hover:bg-nova-surfaceAlt hover:text-white"
              aria-label="Close rival form"
            >
              <X className="h-4 w-4" />
            </button>
          </div>

          <div className="grid gap-3 sm:grid-cols-3">
            <div>
              <label className="mb-1 block text-xs font-semibold text-nova-muted">Display Name *</label>
              <input
                type="text"
                value={draft.displayName}
                onChange={(e) => setDraft({ ...draft, displayName: e.target.value.slice(0, 60) })}
                placeholder="e.g. Rayhan AI"
                className="nova-input"
                required
              />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-nova-muted">Nickname</label>
              <input
                type="text"
                value={draft.nickname}
                onChange={(e) => setDraft({ ...draft, nickname: e.target.value.slice(0, 30) })}
                placeholder="Early Bird"
                className="nova-input"
              />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-nova-muted">Target / Goal Note</label>
              <input
                type="text"
                value={draft.goalNote}
                onChange={(e) => setDraft({ ...draft, goalNote: e.target.value.slice(0, 140) })}
                placeholder="BUET CSE Target"
                className="nova-input"
              />
            </div>
          </div>

          <div className="grid gap-3 sm:grid-cols-3">
            <div>
              <label className="mb-1 block text-xs font-semibold text-nova-muted">Academic Level</label>
              <input
                type="text"
                value={draft.academicLevel}
                onChange={(e) => setDraft({ ...draft, academicLevel: e.target.value.slice(0, 40) })}
                className="nova-input"
              />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-nova-muted">Exam Year</label>
              <input
                type="number"
                min={2025}
                max={2035}
                value={draft.examYear}
                onChange={(e) => setDraft({ ...draft, examYear: Number(e.target.value) || 2027 })}
                className="nova-input"
              />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-nova-muted">Group</label>
              <input
                type="text"
                value={draft.academicGroup}
                onChange={(e) => setDraft({ ...draft, academicGroup: e.target.value.slice(0, 40) })}
                className="nova-input"
              />
            </div>
          </div>

          <div className="grid gap-3 sm:grid-cols-3">
            <div className="sm:col-span-3">
              <label className="mb-1 block text-xs font-semibold text-nova-muted">Subjects (comma-separated)</label>
              <input
                type="text"
                value={draft.subjectsCsv}
                onChange={(e) => setDraft({ ...draft, subjectsCsv: e.target.value.slice(0, 240) })}
                className="nova-input"
              />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-nova-muted">Strong Subject(s)</label>
              <input
                type="text"
                value={draft.strongSubjectsCsv}
                onChange={(e) => setDraft({ ...draft, strongSubjectsCsv: e.target.value.slice(0, 160) })}
                className="nova-input"
              />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-nova-muted">Weak Subject(s)</label>
              <input
                type="text"
                value={draft.weakSubjectsCsv}
                onChange={(e) => setDraft({ ...draft, weakSubjectsCsv: e.target.value.slice(0, 160) })}
                className="nova-input"
              />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-nova-muted">Short Bio</label>
              <input
                type="text"
                value={draft.bio}
                onChange={(e) => setDraft({ ...draft, bio: e.target.value.slice(0, 240) })}
                className="nova-input"
              />
            </div>
          </div>

          <div className="grid gap-3 sm:grid-cols-4">
            <div>
              <label className="mb-1 block text-xs font-semibold text-nova-muted">Preset</label>
              <select
                value={draft.preset}
                onChange={(e) => {
                  const p = e.target.value as PseudoRivalPreset;
                  const pDef = PRESET_DEFAULTS[p];
                  const dDef = DIFFICULTY_DEFAULTS[pDef.difficulty];
                  setDraft({
                    ...draft,
                    preset: p,
                    preferredStudyWindow: pDef.window,
                    difficulty: pDef.difficulty,
                    sessionMinMinutes: pDef.sessionMin,
                    sessionMaxMinutes: pDef.sessionMax,
                    breakMinutes: pDef.breakMin,
                    dailyTargetMinMin: dDef.minMin,
                    dailyTargetMaxMin: dDef.maxMin,
                    weeklyTargetHours: dDef.weeklyHours,
                    consistencyPercent: dDef.consistency
                  });
                }}
                className="nova-input"
              >
                {Object.entries(PRESET_DEFAULTS).map(([k, v]) => (
                  <option key={k} value={k}>
                    {v.label}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-nova-muted">Difficulty</label>
              <select
                value={draft.difficulty}
                onChange={(e) => {
                  const d = e.target.value as RivalDifficulty;
                  const dDef = DIFFICULTY_DEFAULTS[d];
                  setDraft({
                    ...draft,
                    difficulty: d,
                    dailyTargetMinMin: dDef.minMin,
                    dailyTargetMaxMin: dDef.maxMin,
                    weeklyTargetHours: dDef.weeklyHours,
                    consistencyPercent: dDef.consistency
                  });
                }}
                className="nova-input"
              >
                {Object.entries(DIFFICULTY_DEFAULTS).map(([k, v]) => (
                  <option key={k} value={k}>
                    {v.label} ({v.minMin}–{v.maxMin}m)
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-nova-muted">Study Window</label>
              <select
                value={draft.preferredStudyWindow}
                onChange={(e) =>
                  setDraft({ ...draft, preferredStudyWindow: e.target.value as RivalStudyWindow })
                }
                className="nova-input"
              >
                {Object.entries(WINDOW_HOURS).map(([k, v]) => (
                  <option key={k} value={k}>
                    {v.label}
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-nova-muted">Rest Day</label>
              <select
                value={draft.restDayKey}
                onChange={(e) => setDraft({ ...draft, restDayKey: e.target.value as DayOfWeekKey })}
                className="nova-input"
              >
                {DAY_OF_WEEK_KEYS.map((d) => (
                  <option key={d} value={d}>
                    {DAY_LABELS[d]}
                  </option>
                ))}
              </select>
            </div>
          </div>

          {/* Avatar Style + Color Theme Swatches */}
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1.5 block text-xs font-semibold text-nova-muted">Avatar Style</label>
              <div className="flex flex-wrap gap-1.5">
                {AVATAR_STYLES.map((av) => (
                  <button
                    key={av.id}
                    type="button"
                    onClick={() => setDraft({ ...draft, avatarStyle: av.id })}
                    className={`rounded-lg px-2.5 py-1.5 text-xs font-semibold ${
                      draft.avatarStyle === av.id
                        ? 'bg-violet-500 text-white'
                        : 'bg-nova-surfaceAlt text-nova-muted hover:text-white'
                    }`}
                  >
                    {av.label}
                  </button>
                ))}
              </div>
            </div>
            <div>
              <label className="mb-1.5 block text-xs font-semibold text-nova-muted">
                Desk Accent Color ({THEME_SWATCH_LABELS[draft.colorThemeIndex % 6]})
              </label>
              <div className="flex items-center gap-2.5">
                {SUBJECT_COLORS.map((hex, idx) => (
                  <button
                    key={hex}
                    type="button"
                    aria-label={`Select ${THEME_SWATCH_LABELS[idx]} accent`}
                    onClick={() => setDraft({ ...draft, colorThemeIndex: idx })}
                    className={`h-8 w-8 rounded-full border-2 transition-transform ${
                      draft.colorThemeIndex === idx ? 'scale-110 border-white' : 'border-transparent'
                    }`}
                    style={{ backgroundColor: hex }}
                  />
                ))}
              </div>
            </div>
          </div>

          {/* Numeric Bounds Sliders */}
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <div className="flex justify-between text-xs font-semibold">
                <span className="text-nova-muted">Daily Min Target</span>
                <span className="text-indigo-300">{draft.dailyTargetMinMin}m</span>
              </div>
              <input
                type="range"
                min={30}
                max={420}
                step={15}
                value={draft.dailyTargetMinMin}
                onChange={(e) => {
                  const val = Number(e.target.value);
                  setDraft({
                    ...draft,
                    dailyTargetMinMin: val,
                    dailyTargetMaxMin: Math.max(val, draft.dailyTargetMaxMin)
                  });
                }}
                className="w-full accent-indigo-500"
              />
            </div>

            <div>
              <div className="flex justify-between text-xs font-semibold">
                <span className="text-nova-muted">Daily Max Cap (&lt;= 540m / 9h)</span>
                <span className="text-indigo-300">{draft.dailyTargetMaxMin}m</span>
              </div>
              <input
                type="range"
                min={60}
                max={MAX_HEALTHY_DAILY_MINUTES}
                step={15}
                value={draft.dailyTargetMaxMin}
                onChange={(e) => {
                  const val = Math.max(draft.dailyTargetMinMin, Number(e.target.value));
                  setDraft({ ...draft, dailyTargetMaxMin: val });
                }}
                className="w-full accent-indigo-500"
              />
            </div>

            <div>
              <div className="flex justify-between text-xs font-semibold">
                <span className="text-nova-muted">Session Block Range &amp; Break</span>
                <span className="text-indigo-300">
                  {draft.sessionMinMinutes}–{draft.sessionMaxMinutes}m • {draft.breakMinutes}m break
                </span>
              </div>
              <div className="grid grid-cols-3 gap-2">
                <input
                  type="range"
                  min={20}
                  max={90}
                  step={5}
                  value={draft.sessionMinMinutes}
                  onChange={(e) => {
                    const v = Number(e.target.value);
                    setDraft({
                      ...draft,
                      sessionMinMinutes: v,
                      sessionMaxMinutes: Math.max(v, draft.sessionMaxMinutes)
                    });
                  }}
                  title="Min session length"
                  className="accent-indigo-500"
                />
                <input
                  type="range"
                  min={25}
                  max={95}
                  step={5}
                  value={draft.sessionMaxMinutes}
                  onChange={(e) => {
                    const v = Math.max(draft.sessionMinMinutes, Number(e.target.value));
                    setDraft({ ...draft, sessionMaxMinutes: v });
                  }}
                  title="Max session length"
                  className="accent-indigo-500"
                />
                <input
                  type="range"
                  min={5}
                  max={20}
                  step={5}
                  value={draft.breakMinutes}
                  onChange={(e) => setDraft({ ...draft, breakMinutes: Number(e.target.value) })}
                  title="Break minutes"
                  className="accent-indigo-500"
                />
              </div>
            </div>

            <div className="grid grid-cols-3 gap-2">
              <div>
                <div className="flex justify-between text-[11px] font-semibold">
                  <span className="text-nova-muted">Weekly Hrs</span>
                  <span className="text-indigo-300">{draft.weeklyTargetHours}h</span>
                </div>
                <input
                  type="range"
                  min={2}
                  max={56}
                  step={1}
                  value={draft.weeklyTargetHours}
                  onChange={(e) => setDraft({ ...draft, weeklyTargetHours: Number(e.target.value) })}
                  className="w-full accent-indigo-500"
                />
              </div>
              <div>
                <div className="flex justify-between text-[11px] font-semibold">
                  <span className="text-nova-muted">Consistency</span>
                  <span className="text-indigo-300">{draft.consistencyPercent}%</span>
                </div>
                <input
                  type="range"
                  min={20}
                  max={96}
                  step={2}
                  value={draft.consistencyPercent}
                  onChange={(e) => setDraft({ ...draft, consistencyPercent: Number(e.target.value) })}
                  className="w-full accent-indigo-500"
                />
              </div>
              <div>
                <div className="flex justify-between text-[11px] font-semibold">
                  <span className="text-nova-muted">Variability</span>
                  <span className="text-indigo-300">{draft.variabilityPercent}%</span>
                </div>
                <input
                  type="range"
                  min={0}
                  max={45}
                  step={5}
                  value={draft.variabilityPercent}
                  onChange={(e) => setDraft({ ...draft, variabilityPercent: Number(e.target.value) })}
                  className="w-full accent-indigo-500"
                />
              </div>
            </div>
          </div>

          <div className="flex items-center justify-end gap-2">
            <button type="button" onClick={() => setFormOpen(false)} className="nova-btn-secondary">
              Cancel
            </button>
            <button type="submit" disabled={saving || !draft.displayName.trim()} className="nova-btn-primary">
              {saving ? 'Saving...' : draft.id ? 'Save Changes' : 'Create Pseudo Rival'}
            </button>
          </div>
        </form>
      )}

      {battleSubTab === 'ROOM' && (
        <>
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
                      ? 'bg-nova-amber text-[#140B03]'
                      : 'bg-nova-surfaceAlt text-nova-muted hover:text-white'
                  }`}
                >
                  {opt.label}
                </button>
              ))}
            </div>
            <div className="flex items-center gap-2">
              {archivedRivals.length > 0 && (
                <button
                  type="button"
                  onClick={() => setShowArchived((v) => !v)}
                  className="rounded-xl border border-nova-border px-3 py-2 text-xs font-semibold text-nova-muted hover:text-white"
                >
                  {showArchived ? 'Hide' : 'Show'} Archived ({archivedRivals.length})
                </button>
              )}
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
          </div>

          {/* Live Reading Room Desk Cards with Ticking Seconds */}
          <div className="space-y-3">
            {participants.map((p, idx) => {
              const rivalModel = p.isPseudoRival ? rivals.find((r) => r.id === p.id) : undefined;
              const isStudying = p.status === 'STUDYING';
              const liveTotalSeconds = p.isCurrentUser
                ? p.periodStudiedMinutes * 60 + (isFocusing ? activeFocusElapsedSec % 60 : 0)
                : p.periodStudiedMinutes * 60 + (isStudying ? (tickSec + idx * 17) % 60 : 0);
              const blockPct = Math.min(
                100,
                Math.round((p.sessionElapsedMin / Math.max(1, p.sessionTargetMin)) * 100)
              );
              return (
                <div
                  key={p.id}
                  className={`nova-card relative overflow-hidden p-4 ${
                    p.isCurrentUser
                      ? 'border-emerald-500/60 bg-emerald-500/5'
                      : isStudying
                      ? 'border-nova-amber/50'
                      : ''
                  }`}
                >
                  <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                    <div className="flex items-center gap-3.5">
                      <div
                        className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-xl text-sm font-black ${
                          p.rank === 1
                            ? 'bg-nova-amber/20 text-nova-amber'
                            : 'bg-nova-surfaceAlt text-slate-200'
                        }`}
                      >
                        #{p.rank}
                      </div>
                      <RivalAvatarBadge
                        style={p.avatarStyle}
                        themeIndex={p.colorThemeIndex}
                        status={p.status}
                      />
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
                            className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-semibold ${
                              isStudying
                                ? 'bg-nova-amber/20 text-nova-amber'
                                : p.status === 'ON_BREAK'
                                ? 'bg-sky-500/20 text-sky-200'
                                : 'bg-slate-700 text-slate-300'
                            }`}
                          >
                            <Lightbulb className="h-3 w-3" />
                            {p.status.replace('_', ' ')}
                          </span>
                        </div>
                        <p className="mt-0.5 text-xs text-nova-muted">
                          {p.activeSubject} • {p.sessionElapsedMin}/{p.sessionTargetMin}m block •{' '}
                          {p.streakDays}d streak
                          {rivalModel?.goalNote ? ` • ${rivalModel.goalNote}` : ''}
                        </p>
                      </div>
                    </div>

                    <div className="flex items-center justify-between gap-4 sm:justify-end">
                      <div className="text-right">
                        <p className="font-mono text-base font-extrabold text-white nova-tnum">
                          {formatDurationHms(liveTotalSeconds)}
                        </p>
                        <p className="text-xs font-semibold text-nova-amber nova-tnum">
                          {p.scorePoints} pts
                        </p>
                      </div>
                      {rivalModel && (
                        <div className="flex items-center gap-1">
                          <button
                            type="button"
                            title="Edit Rival"
                            onClick={() => openEditModal(rivalModel)}
                            className="rounded-lg p-2 text-nova-muted hover:bg-nova-surfaceAlt hover:text-sky-300"
                          >
                            <Pencil className="h-4 w-4" />
                          </button>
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
                            title="Archive Rival"
                            onClick={() => onSaveRival({ ...rivalModel, archived: true })}
                            className="rounded-lg p-2 text-nova-muted hover:bg-nova-surfaceAlt hover:text-amber-300"
                          >
                            <Archive className="h-4 w-4" />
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

                  {/* Block Progress Strip */}
                  <div className="mt-3 h-1.5 overflow-hidden rounded-full bg-nova-bg">
                    <div
                      className={`h-full rounded-full transition-all ${
                        p.isCurrentUser ? 'bg-emerald-400' : isStudying ? 'bg-nova-amber' : 'bg-sky-400'
                      }`}
                      style={{ width: `${blockPct}%` }}
                    />
                  </div>
                </div>
              );
            })}
          </div>

          {/* Archived Rivals Section */}
          {showArchived && archivedRivals.length > 0 && (
            <div className="nova-card space-y-3 p-4">
              <h3 className="text-sm font-bold text-nova-muted">Archived Pseudo Rivals</h3>
              {archivedRivals.map((r) => (
                <div
                  key={r.id}
                  className="flex items-center justify-between rounded-xl bg-nova-surfaceAlt px-3.5 py-2.5 text-sm"
                >
                  <div>
                    <span className="font-semibold text-slate-200">{r.displayName}</span>
                    <span className="ml-2 text-xs text-nova-muted">
                      ({r.difficulty} • {r.subjectsCsv})
                    </span>
                  </div>
                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      onClick={() => onSaveRival({ ...r, archived: false })}
                      className="inline-flex items-center gap-1 rounded-lg bg-nova-amber/20 px-2.5 py-1 text-xs font-bold text-nova-amber hover:bg-nova-amber/30"
                    >
                      <ArchiveRestore className="h-3.5 w-3.5" /> Restore
                    </button>
                    <button
                      type="button"
                      onClick={() => onDeleteRival(r.id)}
                      className="rounded-lg p-1.5 text-nova-muted hover:text-rose-300"
                      title="Delete permanently"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </>
      )}

      {battleSubTab === 'CHALLENGES' && (
        <section className="space-y-4">
          {onUpsertChallenge && (
            <form
              onSubmit={async (e) => {
                e.preventDefault();
                if (!newChallengeTitle.trim()) return;
                await onUpsertChallenge({
                  title: newChallengeTitle.trim(),
                  category: 'STUDY_PLAN',
                  targetValue: 7,
                  currentProgress: 0,
                  unitLabel: 'days',
                  joined: true
                });
                setNewChallengeTitle('');
              }}
              className="nova-card flex gap-2.5 p-4"
            >
              <input
                type="text"
                value={newChallengeTitle}
                onChange={(e) => setNewChallengeTitle(e.target.value)}
                placeholder="Start a 7-day wake-up, sit-down, or physics sprint challenge..."
                className="nova-input flex-1"
              />
              <button type="submit" className="nova-btn-primary shrink-0">
                <Plus className="h-4 w-4" /> Create
              </button>
            </form>
          )}
          <div className="grid gap-3 sm:grid-cols-2">
            {challenges.map((ch) => {
              const pct = Math.min(
                100,
                Math.round((ch.currentProgress / Math.max(1, ch.targetValue)) * 100)
              );
              return (
                <div key={ch.id} className="nova-card space-y-2.5 p-4">
                  <div className="flex items-center justify-between gap-2">
                    <span className="inline-flex items-center gap-1 rounded-full bg-nova-amber/15 px-2.5 py-0.5 text-[10px] font-bold text-nova-amber">
                      <Flame className="h-3 w-3" /> {ch.category.replace('_', ' ')}
                    </span>
                    <span className="font-mono text-xs font-bold text-white nova-tnum">
                      {ch.currentProgress}/{ch.targetValue} {ch.unitLabel}
                    </span>
                  </div>
                  <p className="text-sm font-bold text-white">{ch.title}</p>
                  <div className="h-1.5 overflow-hidden rounded-full bg-nova-bg">
                    <div className="h-full rounded-full bg-nova-amber" style={{ width: `${pct}%` }} />
                  </div>
                  {onUpsertChallenge && (
                    <button
                      type="button"
                      onClick={() =>
                        onUpsertChallenge({
                          ...ch,
                          joined: true,
                          currentProgress: Math.min(ch.targetValue, ch.currentProgress + 1)
                        })
                      }
                      className="nova-btn-secondary w-full py-1.5 text-xs"
                    >
                      Log +1 {ch.unitLabel}
                    </button>
                  )}
                </div>
              );
            })}
            {challenges.length === 0 && (
              <div className="nova-card p-6 text-center text-sm text-nova-muted sm:col-span-2">
                No study challenges active yet. Create one above to sync across your devices.
              </div>
            )}
          </div>
        </section>
      )}

      {battleSubTab === 'RANKINGS' && (
        <section className="space-y-4">
          {(() => {
            const derivedXp = Math.max(
              0,
              profile.xpPoints +
                analytics.verifiedStudyMinutesWeek * 2 +
                analytics.completedTopicsCount * 20
            );
            const currentTier = tierForXp(derivedXp);
            return (
              <>
                <div className="nova-card flex items-center justify-between gap-4 border-nova-amber/40 p-5">
                  <div className="flex items-center gap-3">
                    <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-nova-amber/20 text-nova-amber">
                      <Award className="h-6 w-6" />
                    </div>
                    <div>
                      <p className="text-xs font-bold uppercase tracking-wider text-nova-amber">
                        {currentTier.badgeTag} • Real Verified League
                      </p>
                      <h3 className="text-xl font-extrabold text-white">
                        {profile.displayName} — {currentTier.title}
                      </h3>
                    </div>
                  </div>
                  <p className="font-mono text-2xl font-black text-nova-amber nova-tnum">
                    {derivedXp.toLocaleString()} XP
                  </p>
                </div>
                <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
                  {LEADERBOARD_TIERS.map((tier) => {
                    const unlocked = derivedXp >= tier.minXp;
                    return (
                      <div
                        key={tier.id}
                        className={`nova-card p-4 ${
                          currentTier.id === tier.id
                            ? 'border-nova-amber bg-nova-amber/10'
                            : unlocked
                            ? 'border-emerald-500/30'
                            : 'opacity-65'
                        }`}
                      >
                        <p className="text-xs font-bold text-nova-muted">{tier.badgeTag}</p>
                        <p className="mt-1 text-base font-extrabold text-white">{tier.title}</p>
                        <p className="font-mono text-xs text-nova-muted nova-tnum">
                          {tier.minXp.toLocaleString()}+ XP
                        </p>
                      </div>
                    );
                  })}
                </div>
              </>
            );
          })()}
        </section>
      )}
    </div>
  );
}
