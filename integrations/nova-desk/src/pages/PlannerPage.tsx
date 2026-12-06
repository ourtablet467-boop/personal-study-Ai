import { useMemo, useState } from 'react';
import { BookOpen, ClipboardList, Plus, Trash2 } from 'lucide-react';
import {
  DAY_LABELS,
  DAY_OF_WEEK_KEYS,
  SUBJECT_COLORS,
  type DayOfWeekKey,
  type StudySubject,
  type StudyTopic
} from '../lib/models';
import { dayKeyToday } from '../lib/dateUtils';
import { parseWeeklyPlanDraft, type ParsedPlanBatch } from '../lib/weeklyPlanParser';

interface PlannerPageProps {
  subjects: StudySubject[];
  topics: StudyTopic[];
  onAddSubject: (p: {
    name: string;
    colorIndex: number;
    weeklyTargetHours: number;
    plannedDays: DayOfWeekKey[];
  }) => Promise<string>;
  onDeleteSubject: (subjectId: string, childTopicIds: string[]) => Promise<void>;
  onAddTopic: (p: {
    subjectId: string;
    chapterTitle: string;
    topicTitle: string;
    dayOfWeek: DayOfWeekKey;
    estimatedMinutes: number;
  }) => Promise<void>;
  onToggleTopic: (topicId: string, completed: boolean) => Promise<void>;
  onDeleteTopic: (topicId: string) => Promise<void>;
}

export function PlannerPage({
  subjects,
  topics,
  onAddSubject,
  onDeleteSubject,
  onAddTopic,
  onToggleTopic,
  onDeleteTopic
}: PlannerPageProps) {
  const [selectedDay, setSelectedDay] = useState<'ALL' | DayOfWeekKey>(dayKeyToday());

  // Add subject state
  const [subName, setSubName] = useState('');
  const [subHours, setSubHours] = useState('4');
  const [subColor, setSubColor] = useState(0);
  const [subDays, setSubDays] = useState<DayOfWeekKey[]>(['MON', 'WED', 'FRI']);

  // Add topic state
  const [topicSubjectId, setTopicSubjectId] = useState(subjects[0]?.id ?? '');
  const [topicChapter, setTopicChapter] = useState('');
  const [topicTitle, setTopicTitle] = useState('');
  const [topicDay, setTopicDay] = useState<DayOfWeekKey>(dayKeyToday());
  const [topicMin, setTopicMin] = useState('40');

  // Paste-a-plan parser modal/drawer
  const [pasteOpen, setPasteOpen] = useState(false);
  const [draftText, setDraftText] = useState('');
  const [parsedBatch, setParsedBatch] = useState<ParsedPlanBatch | null>(null);
  const [importing, setImporting] = useState(false);

  const effectiveSubjectId = topicSubjectId || subjects[0]?.id || '';

  const filteredTopics = useMemo(() => {
    if (selectedDay === 'ALL') return topics;
    return topics.filter((t) => t.dayOfWeek === selectedDay);
  }, [topics, selectedDay]);

  async function handleAddSubject(e: React.FormEvent) {
    e.preventDefault();
    if (!subName.trim()) return;
    const newId = await onAddSubject({
      name: subName.trim(),
      colorIndex: subColor,
      weeklyTargetHours: Number(subHours) || 3,
      plannedDays: subDays.length > 0 ? subDays : DAY_OF_WEEK_KEYS
    });
    setSubName('');
    setTopicSubjectId(newId);
  }

  const [topicError, setTopicError] = useState<string | null>(null);

  async function handleAddTopic(e: React.FormEvent) {
    e.preventDefault();
    const cleanChapter = topicChapter.trim();
    const cleanTopic = topicTitle.trim();
    if (!effectiveSubjectId || !cleanTopic) {
      setTopicError('Topic title is required.');
      return;
    }
    if (cleanChapter.length > 300 || cleanTopic.length > 500) {
      setTopicError('Keep chapter <= 300 chars and topic <= 500 chars.');
      return;
    }
    setTopicError(null);
    await onAddTopic({
      subjectId: effectiveSubjectId,
      chapterTitle: cleanChapter,
      topicTitle: cleanTopic,
      dayOfWeek: topicDay,
      estimatedMinutes: Number(topicMin) || 30
    });
    setTopicTitle('');
    setTopicChapter('');
  }

  function handleParseDraft() {
    const batch = parseWeeklyPlanDraft({
      rawText: draftText,
      existingSubjects: subjects,
      existingTopics: topics,
      defaultDay: selectedDay === 'ALL' ? dayKeyToday() : selectedDay,
      defaultSubject: subjects.find((s) => s.id === effectiveSubjectId) ?? null
    });
    setParsedBatch(batch);
  }

  async function handleConfirmImport() {
    if (!parsedBatch) return;
    setImporting(true);
    try {
      const nameToId = new Map<string, string>();
      for (const s of subjects) {
        nameToId.set(s.name.trim().toLowerCase(), s.id);
      }
      for (const s of parsedBatch.subjects) {
        if (!s.included) continue;
        if (s.existingSubjectId) {
          nameToId.set(s.name.trim().toLowerCase(), s.existingSubjectId);
        } else if (!nameToId.has(s.name.trim().toLowerCase())) {
          const createdId = await onAddSubject({
            name: s.name,
            colorIndex: s.colorIndex,
            weeklyTargetHours: 3,
            plannedDays: DAY_OF_WEEK_KEYS
          });
          nameToId.set(s.name.trim().toLowerCase(), createdId);
        }
      }
      for (const t of parsedBatch.topics) {
        if (!t.included) continue;
        const sid = t.existingSubjectId ?? nameToId.get(t.subjectName.trim().toLowerCase());
        if (!sid) continue;
        await onAddTopic({
          subjectId: sid,
          chapterTitle: t.chapterTitle,
          topicTitle: t.topicTitle,
          dayOfWeek: t.dayOfWeek,
          estimatedMinutes: t.estimatedMinutes
        });
      }
      setParsedBatch(null);
      setDraftText('');
      setPasteOpen(false);
    } finally {
      setImporting(false);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-2xl font-extrabold text-white">Weekly Study Planner</h2>
          <p className="text-sm text-nova-muted">
            Subjects and topics sync live with NOVA Mobile across Android &amp; Desktop.
          </p>
        </div>
        <button
          type="button"
          onClick={() => setPasteOpen((v) => !v)}
          className="nova-btn-secondary"
        >
          <ClipboardList className="h-4 w-4 text-indigo-300" />
          {pasteOpen ? 'Close Plan Importer' : 'Paste Syllabus / Plan'}
        </button>
      </div>

      {/* Paste-a-plan review drawer */}
      {pasteOpen && (
        <section className="nova-card space-y-4 border-indigo-500/40 p-5">
          <h3 className="text-base font-bold text-white">
            Smart Plan Parser (English &amp; বাংলা Supported)
          </h3>
          <textarea
            rows={5}
            value={draftText}
            onChange={(e) => setDraftText(e.target.value)}
            placeholder={`Example:\nPhysics:\n- Vector Calculus (Mon, 45m)\n- Rotational Motion (Wed, 1 hr)\nChemistry:\n- Organic Mechanisms (Thu, 50m)`}
            className="nova-input font-mono text-xs"
          />
          <div className="flex flex-wrap items-center gap-3">
            <button
              type="button"
              onClick={handleParseDraft}
              disabled={!draftText.trim()}
              className="nova-btn-primary"
            >
              Parse Plan Preview
            </button>
            {parsedBatch && (
              <span className="text-xs text-nova-muted">
                Found {parsedBatch.topics.filter((t) => t.included).length} new topics across{' '}
                {parsedBatch.subjects.length} subjects (duplicates auto-skipped).
              </span>
            )}
          </div>

          {parsedBatch && parsedBatch.topics.length > 0 && (
            <div className="space-y-3 border-t border-nova-border pt-4">
              <div className="max-h-60 space-y-2 overflow-y-auto pr-1">
                {parsedBatch.topics.map((item, idx) => (
                  <label
                    key={item.id}
                    className="flex items-center justify-between gap-3 rounded-xl bg-nova-surfaceAlt/70 px-3 py-2 text-xs"
                  >
                    <div className="flex items-center gap-2.5">
                      <input
                        type="checkbox"
                        checked={item.included}
                        onChange={(e) => {
                          const next = [...parsedBatch.topics];
                          next[idx] = { ...item, included: e.target.checked };
                          setParsedBatch({ ...parsedBatch, topics: next });
                        }}
                        className="h-4 w-4 accent-indigo-500"
                      />
                      <div>
                        <p className="font-semibold text-white">{item.topicTitle}</p>
                        <p className="text-[11px] text-nova-muted">
                          {item.subjectName} • {item.dayOfWeek} • {item.estimatedMinutes}m
                          {item.isDuplicate ? ' • Duplicate (unchecked)' : ''}
                          {item.uncertaintyReason ? ` • ${item.uncertaintyReason}` : ''}
                        </p>
                      </div>
                    </div>
                  </label>
                ))}
              </div>
              <button
                type="button"
                onClick={handleConfirmImport}
                disabled={importing}
                className="nova-btn-primary"
              >
                {importing ? 'Importing to Firestore...' : 'Confirm & Add Selected Topics'}
              </button>
            </div>
          )}
        </section>
      )}

      {/* Subjects Grid + Add Subject */}
      <section className="grid gap-4 lg:grid-cols-3">
        <form onSubmit={handleAddSubject} className="nova-card space-y-3 p-5">
          <h3 className="text-sm font-bold text-white">Add Subject</h3>
          <input
            type="text"
            value={subName}
            onChange={(e) => setSubName(e.target.value)}
            placeholder="e.g. Physics 1st Paper"
            className="nova-input"
          />
          <div className="grid grid-cols-2 gap-2">
            <div>
              <label className="mb-1 block text-[11px] text-nova-muted">Weekly Hours</label>
              <input
                type="number"
                step="0.5"
                min="0.5"
                max="60"
                value={subHours}
                onChange={(e) => setSubHours(e.target.value)}
                className="nova-input"
              />
            </div>
            <div>
              <label className="mb-1 block text-[11px] text-nova-muted">Tag Color</label>
              <div className="flex items-center gap-1.5 pt-2">
                {SUBJECT_COLORS.map((hex, i) => (
                  <button
                    key={hex}
                    type="button"
                    aria-label={`Color ${i + 1}`}
                    onClick={() => setSubColor(i)}
                    className={`h-6 w-6 rounded-full border-2 ${
                      subColor === i ? 'border-white scale-110' : 'border-transparent'
                    }`}
                    style={{ backgroundColor: hex }}
                  />
                ))}
              </div>
            </div>
          </div>
          <div className="flex flex-wrap gap-1.5">
            {DAY_OF_WEEK_KEYS.map((day) => {
              const active = subDays.includes(day);
              return (
                <button
                  key={day}
                  type="button"
                  onClick={() =>
                    setSubDays((prev) =>
                      prev.includes(day) ? prev.filter((d) => d !== day) : [...prev, day]
                    )
                  }
                  className={`rounded-lg px-2 py-1 text-[11px] font-semibold ${
                    active ? 'bg-indigo-500 text-white' : 'bg-nova-surfaceAlt text-nova-muted'
                  }`}
                >
                  {DAY_LABELS[day]}
                </button>
              );
            })}
          </div>
          <button type="submit" className="nova-btn-primary w-full">
            <Plus className="h-4 w-4" /> Create Subject
          </button>
        </form>

        <div className="nova-card p-5 lg:col-span-2">
          <h3 className="flex items-center gap-2 text-sm font-bold text-white">
            <BookOpen className="h-4 w-4 text-indigo-300" /> Your Subjects ({subjects.length})
          </h3>
          <div className="mt-3 grid gap-3 sm:grid-cols-2">
            {subjects.map((subj) => {
              const childTopics = topics.filter((t) => t.subjectId === subj.id);
              const doneCount = childTopics.filter((t) => t.completed).length;
              const hex = SUBJECT_COLORS[subj.colorIndex % SUBJECT_COLORS.length];
              return (
                <div key={subj.id} className="nova-card-subtle flex items-start justify-between p-3.5">
                  <div>
                    <div className="flex items-center gap-2">
                      <span className="h-3 w-3 rounded-full" style={{ backgroundColor: hex }} />
                      <p className="font-bold text-white">{subj.name}</p>
                    </div>
                    <p className="mt-1 text-xs text-nova-muted">
                      {subj.weeklyTargetHours}h/wk • {doneCount}/{childTopics.length} topics done
                    </p>
                    <p className="mt-1 text-[11px] text-slate-400">
                      {subj.plannedDays.join(', ') || 'All days'}
                    </p>
                  </div>
                  <button
                    type="button"
                    aria-label={`Delete ${subj.name}`}
                    onClick={() =>
                      onDeleteSubject(
                        subj.id,
                        childTopics.map((t) => t.id)
                      )
                    }
                    className="rounded-lg p-1.5 text-slate-400 hover:bg-rose-500/15 hover:text-rose-300"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>
              );
            })}
            {subjects.length === 0 && (
              <p className="text-xs text-nova-muted">
                No subjects yet. Add one on the left or paste a study plan above.
              </p>
            )}
          </div>
        </div>
      </section>

      {/* Topics List & Add Topic */}
      <section className="nova-card space-y-4 p-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h3 className="text-base font-bold text-white">Scheduled Topics</h3>
          <div className="flex flex-wrap gap-1.5">
            <button
              type="button"
              onClick={() => setSelectedDay('ALL')}
              className={`rounded-lg px-2.5 py-1 text-xs font-semibold ${
                selectedDay === 'ALL'
                  ? 'bg-indigo-500 text-white'
                  : 'bg-nova-surfaceAlt text-nova-muted hover:text-white'
              }`}
            >
              All Days ({topics.length})
            </button>
            {DAY_OF_WEEK_KEYS.map((day) => (
              <button
                key={day}
                type="button"
                onClick={() => setSelectedDay(day)}
                className={`rounded-lg px-2.5 py-1 text-xs font-semibold ${
                  selectedDay === day
                    ? 'bg-indigo-500 text-white'
                    : 'bg-nova-surfaceAlt text-nova-muted hover:text-white'
                }`}
              >
                {DAY_LABELS[day]}
              </button>
            ))}
          </div>
        </div>

        {/* Add Topic Form */}
        {subjects.length > 0 && (
          <form onSubmit={handleAddTopic} className="space-y-2.5">
            <div className="grid gap-2.5 sm:grid-cols-5">
              <select
                value={effectiveSubjectId}
                onChange={(e) => setTopicSubjectId(e.target.value)}
                className="nova-input"
              >
                {subjects.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name}
                  </option>
                ))}
              </select>
              <input
                type="text"
                value={topicChapter}
                onChange={(e) => setTopicChapter(e.target.value)}
                placeholder="Chapter (optional, up to 300 chars)"
                maxLength={320}
                className="nova-input"
              />
              <textarea
                rows={2}
                value={topicTitle}
                onChange={(e) => setTopicTitle(e.target.value)}
                placeholder="Topic title (up to 500 chars)"
                maxLength={520}
                className="nova-input sm:col-span-2"
              />
              <div className="flex flex-col gap-2">
                <div className="flex gap-2">
                  <select
                    value={topicDay}
                    onChange={(e) => setTopicDay(e.target.value as DayOfWeekKey)}
                    className="nova-input"
                  >
                    {DAY_OF_WEEK_KEYS.map((d) => (
                      <option key={d} value={d}>
                        {DAY_LABELS[d]}
                      </option>
                    ))}
                  </select>
                  <input
                    type="number"
                    min={5}
                    max={480}
                    value={topicMin}
                    onChange={(e) => setTopicMin(e.target.value)}
                    className="nova-input w-20"
                    title="Estimated minutes"
                  />
                </div>
                <button type="submit" className="nova-btn-primary">
                  <Plus className="h-4 w-4" /> Add Topic
                </button>
              </div>
            </div>
            <div className="flex flex-wrap items-center justify-between gap-2 text-[11px] text-nova-muted">
              <span>
                Chapter {topicChapter.trim().length}/300 • Topic {topicTitle.trim().length}/500
              </span>
              {topicError && <span className="font-semibold text-rose-300">{topicError}</span>}
            </div>
          </form>
        )}

        <div className="space-y-2">
          {filteredTopics.map((topic) => {
            const subj = subjects.find((s) => s.id === topic.subjectId);
            const hex = subj ? SUBJECT_COLORS[subj.colorIndex % SUBJECT_COLORS.length] : '#6366F1';
            return (
              <div
                key={topic.id}
                className="flex items-center justify-between gap-3 rounded-xl bg-nova-surfaceAlt/60 px-3.5 py-2.5"
              >
                <label className="flex flex-1 cursor-pointer items-center gap-3">
                  <input
                    type="checkbox"
                    checked={topic.completed}
                    onChange={(e) => onToggleTopic(topic.id, e.target.checked)}
                    className="h-4 w-4 accent-indigo-500"
                  />
                  <div className="min-w-0">
                    <p
                      className={`text-sm font-semibold ${
                        topic.completed ? 'text-nova-muted line-through' : 'text-white'
                      }`}
                    >
                      {topic.topicTitle}
                    </p>
                    <p className="flex items-center gap-2 text-xs text-nova-muted">
                      <span
                        className="inline-block h-2 w-2 rounded-full"
                        style={{ backgroundColor: hex }}
                      />
                      <span>{subj?.name ?? 'Subject'}</span>
                      {topic.chapterTitle && <span>• {topic.chapterTitle}</span>}
                      <span>• {DAY_LABELS[topic.dayOfWeek]}</span>
                      <span>• {topic.estimatedMinutes}m</span>
                    </p>
                  </div>
                </label>
                <button
                  type="button"
                  aria-label={`Delete ${topic.topicTitle}`}
                  onClick={() => onDeleteTopic(topic.id)}
                  className="rounded-lg p-1.5 text-slate-400 hover:bg-rose-500/15 hover:text-rose-300"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            );
          })}
          {filteredTopics.length === 0 && (
            <p className="py-4 text-center text-sm text-nova-muted">
              No topics scheduled for this filter.
            </p>
          )}
        </div>
      </section>
    </div>
  );
}
