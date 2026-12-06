import { useState } from 'react';
import { Brain, Check, GraduationCap, Plus, Trash2, User } from 'lucide-react';
import {
  computeGradeLabel,
  computeProfileCompleteness,
  type AcademicRecord,
  type MemoryCategory,
  type PersonalMemory,
  type StudySubject,
  type UserProfile
} from '../lib/models';
import { todayDateKey } from '../lib/dateUtils';

interface ProfilePageProps {
  profile: UserProfile;
  memories: PersonalMemory[];
  records: AcademicRecord[];
  subjects: StudySubject[];
  onSaveProfile: (patch: Partial<Omit<UserProfile, 'userId'>>) => Promise<void>;
  onSaveMemory: (m: {
    id?: string;
    category: MemoryCategory;
    title: string;
    content: string;
    confirmedByUser: boolean;
    active: boolean;
  }) => Promise<void>;
  onDeleteMemory: (id: string) => Promise<void>;
  onAddRecord: (r: {
    examTitle: string;
    subjectName: string;
    examDateKey: string;
    marks: number;
    maxMarks: number;
    topicNotes: string;
  }) => Promise<void>;
  onDeleteRecord: (id: string) => Promise<void>;
}

export function ProfilePage({
  profile,
  memories,
  records,
  subjects,
  onSaveProfile,
  onSaveMemory,
  onDeleteMemory,
  onAddRecord,
  onDeleteRecord
}: ProfilePageProps) {
  const completeness = computeProfileCompleteness(profile, memories, records, subjects);

  // Academic Identity form
  const [displayName, setDisplayName] = useState(profile.displayName);
  const [collegeName, setCollegeName] = useState(profile.collegeName);
  const [educationBoard, setEducationBoard] = useState(profile.educationBoard);
  const [academicLevel, setAcademicLevel] = useState(profile.academicLevel);
  const [academicGroup, setAcademicGroup] = useState(profile.academicGroup);
  const [examYear, setExamYear] = useState(String(profile.examYear));
  const [mainTarget, setMainTarget] = useState(profile.mainAcademicTarget);
  const [admissionGoal, setAdmissionGoal] = useState(profile.admissionGoal);
  const [scheduleSummary, setScheduleSummary] = useState(profile.collegeScheduleSummary);
  const [savedNotice, setSavedNotice] = useState(false);

  // Know Me memory form
  const [memCat, setMemCat] = useState<MemoryCategory>('ACADEMIC');
  const [memTitle, setMemTitle] = useState('');
  const [memContent, setMemContent] = useState('');

  // Exam Record form
  const [examTitle, setExamTitle] = useState('');
  const [examSubject, setExamSubject] = useState(subjects[0]?.name ?? 'Physics');
  const [examDate, setExamDate] = useState(todayDateKey());
  const [examMarks, setExamMarks] = useState('');
  const [examMaxMarks, setExamMaxMarks] = useState('100');
  const [examNotes, setExamNotes] = useState('');

  async function submitProfile(e: React.FormEvent) {
    e.preventDefault();
    await onSaveProfile({
      displayName: displayName.trim() || 'Learner',
      collegeName: collegeName.trim(),
      educationBoard: educationBoard.trim(),
      academicLevel: academicLevel.trim() || 'HSC',
      academicGroup: academicGroup.trim() || 'Science',
      examYear: Math.min(2040, Math.max(2024, Number(examYear) || 2027)),
      mainAcademicTarget: mainTarget.trim(),
      admissionGoal: admissionGoal.trim(),
      collegeScheduleSummary: scheduleSummary.trim(),
      onboardingCompleted: true
    });
    setSavedNotice(true);
    setTimeout(() => setSavedNotice(false), 2500);
  }

  async function submitMemory(e: React.FormEvent) {
    e.preventDefault();
    if (!memTitle.trim() || !memContent.trim()) return;
    await onSaveMemory({
      category: memCat,
      title: memTitle.trim(),
      content: memContent.trim(),
      confirmedByUser: true,
      active: true
    });
    setMemTitle('');
    setMemContent('');
  }

  async function submitRecord(e: React.FormEvent) {
    e.preventDefault();
    const m = Number(examMarks);
    const maxM = Number(examMaxMarks);
    if (!examTitle.trim() || !examSubject.trim() || Number.isNaN(m) || Number.isNaN(maxM) || maxM <= 0) {
      return;
    }
    await onAddRecord({
      examTitle: examTitle.trim(),
      subjectName: examSubject.trim(),
      examDateKey: examDate,
      marks: m,
      maxMarks: maxM,
      topicNotes: examNotes.trim()
    });
    setExamTitle('');
    setExamMarks('');
    setExamNotes('');
  }

  const pendingMemories = memories.filter((m) => !m.confirmedByUser && m.active);
  const confirmedMemories = memories.filter((m) => m.confirmedByUser && m.active);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-2xl font-extrabold text-white">Academic Identity &amp; Records</h2>
          <p className="text-sm text-nova-muted">
            Shared learner profile, Know Me memory bank, and exam progress.
          </p>
        </div>
        <div className="rounded-xl bg-indigo-500/15 px-4 py-2 text-xs font-bold text-indigo-200">
          Profile Completeness: {completeness}%
        </div>
      </div>

      {/* Academic Identity Editor */}
      <form onSubmit={submitProfile} className="nova-card space-y-4 p-5">
        <div className="flex items-center justify-between">
          <h3 className="flex items-center gap-2 text-base font-bold text-white">
            <User className="h-4 w-4 text-indigo-300" /> Academic Profile
          </h3>
          {savedNotice && <span className="text-xs font-semibold text-emerald-300">Saved to Cloud!</span>}
        </div>
        <div className="grid gap-3 sm:grid-cols-3">
          <input
            type="text"
            value={displayName}
            onChange={(e) => setDisplayName(e.target.value)}
            placeholder="Display Name"
            className="nova-input"
          />
          <input
            type="text"
            value={collegeName}
            onChange={(e) => setCollegeName(e.target.value)}
            placeholder="College / Institution"
            className="nova-input"
          />
          <input
            type="text"
            value={educationBoard}
            onChange={(e) => setEducationBoard(e.target.value)}
            placeholder="Education Board"
            className="nova-input"
          />
          <input
            type="text"
            value={academicLevel}
            onChange={(e) => setAcademicLevel(e.target.value)}
            placeholder="Academic Level (e.g. HSC)"
            className="nova-input"
          />
          <input
            type="text"
            value={academicGroup}
            onChange={(e) => setAcademicGroup(e.target.value)}
            placeholder="Group (e.g. Science)"
            className="nova-input"
          />
          <input
            type="number"
            min={2024}
            max={2040}
            value={examYear}
            onChange={(e) => setExamYear(e.target.value)}
            placeholder="Exam Year"
            className="nova-input"
          />
          <input
            type="text"
            value={mainTarget}
            onChange={(e) => setMainTarget(e.target.value)}
            placeholder="Main Academic Target (e.g. Golden A+)"
            className="nova-input sm:col-span-2"
          />
          <input
            type="text"
            value={admissionGoal}
            onChange={(e) => setAdmissionGoal(e.target.value)}
            placeholder="Admission Goal (e.g. BUET CSE)"
            className="nova-input"
          />
        </div>
        <input
          type="text"
          value={scheduleSummary}
          onChange={(e) => setScheduleSummary(e.target.value)}
          placeholder="College & coaching schedule summary..."
          className="nova-input"
        />
        <button type="submit" className="nova-btn-primary">
          Save Academic Identity
        </button>
      </form>

      {/* Know Me Personal Memory Bank */}
      <section className="nova-card space-y-4 p-5">
        <h3 className="flex items-center gap-2 text-base font-bold text-white">
          <Brain className="h-4 w-4 text-violet-300" /> Know Me Personal Memory Bank
        </h3>

        {pendingMemories.length > 0 && (
          <div className="space-y-2 rounded-xl border border-amber-500/40 bg-amber-500/10 p-3.5">
            <p className="text-xs font-bold text-amber-200">
              Pending Confirmation ({pendingMemories.length})
            </p>
            {pendingMemories.map((m) => (
              <div key={m.id} className="flex items-center justify-between gap-2 text-xs">
                <div>
                  <span className="font-semibold text-white">{m.title}:</span>{' '}
                  <span className="text-slate-200">{m.content}</span>
                </div>
                <div className="flex gap-1.5">
                  <button
                    type="button"
                    onClick={() =>
                      onSaveMemory({
                        id: m.id,
                        category: m.category,
                        title: m.title,
                        content: m.content,
                        confirmedByUser: true,
                        active: true
                      })
                    }
                    className="rounded-lg bg-emerald-500/20 px-2.5 py-1 font-semibold text-emerald-200 hover:bg-emerald-500/30"
                  >
                    <Check className="inline h-3.5 w-3.5" /> Confirm
                  </button>
                  <button
                    type="button"
                    onClick={() => onDeleteMemory(m.id)}
                    className="rounded-lg bg-rose-500/20 px-2 py-1 text-rose-200"
                  >
                    Dismiss
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}

        <form onSubmit={submitMemory} className="grid gap-2.5 sm:grid-cols-4">
          <select
            value={memCat}
            onChange={(e) => setMemCat(e.target.value as MemoryCategory)}
            className="nova-input"
          >
            <option value="ACADEMIC">Academic</option>
            <option value="SCHEDULE">Schedule</option>
            <option value="GOAL">Goal</option>
            <option value="PREFERENCE">Preference</option>
            <option value="BEHAVIOR">Behavior</option>
          </select>
          <input
            type="text"
            value={memTitle}
            onChange={(e) => setMemTitle(e.target.value)}
            placeholder="Memory title"
            className="nova-input"
          />
          <input
            type="text"
            value={memContent}
            onChange={(e) => setMemContent(e.target.value)}
            placeholder="Detail NOVA should remember"
            className="nova-input"
          />
          <button type="submit" className="nova-btn-primary">
            <Plus className="h-4 w-4" /> Save Memory
          </button>
        </form>

        <div className="grid gap-2.5 sm:grid-cols-2">
          {confirmedMemories.map((m) => (
            <div key={m.id} className="nova-card-subtle flex items-start justify-between p-3 text-xs">
              <div>
                <span className="rounded bg-indigo-500/20 px-1.5 py-0.5 text-[10px] font-bold text-indigo-200">
                  {m.category}
                </span>
                <p className="mt-1 font-bold text-white">{m.title}</p>
                <p className="mt-0.5 text-nova-muted">{m.content}</p>
              </div>
              <button
                type="button"
                aria-label={`Delete ${m.title}`}
                onClick={() => onDeleteMemory(m.id)}
                className="rounded-lg p-1 text-slate-400 hover:text-rose-300"
              >
                <Trash2 className="h-4 w-4" />
              </button>
            </div>
          ))}
          {confirmedMemories.length === 0 && (
            <p className="text-xs text-nova-muted">No confirmed memories saved yet.</p>
          )}
        </div>
      </section>

      {/* Academic Exam Records */}
      <section className="nova-card space-y-4 p-5">
        <h3 className="flex items-center gap-2 text-base font-bold text-white">
          <GraduationCap className="h-4 w-4 text-emerald-300" /> Academic Exam Records ({records.length})
        </h3>

        <form onSubmit={submitRecord} className="grid gap-2.5 sm:grid-cols-6">
          <input
            type="text"
            value={examTitle}
            onChange={(e) => setExamTitle(e.target.value)}
            placeholder="Exam title"
            className="nova-input sm:col-span-2"
          />
          <input
            type="text"
            value={examSubject}
            onChange={(e) => setExamSubject(e.target.value)}
            placeholder="Subject"
            className="nova-input"
          />
          <input
            type="date"
            value={examDate}
            onChange={(e) => setExamDate(e.target.value)}
            className="nova-input"
          />
          <div className="flex gap-1.5">
            <input
              type="number"
              min={0}
              step="0.5"
              value={examMarks}
              onChange={(e) => setExamMarks(e.target.value)}
              placeholder="Marks"
              className="nova-input"
            />
            <input
              type="number"
              min={1}
              step="1"
              value={examMaxMarks}
              onChange={(e) => setExamMaxMarks(e.target.value)}
              placeholder="Max"
              className="nova-input"
            />
          </div>
          <button type="submit" className="nova-btn-primary">
            <Plus className="h-4 w-4" /> Add Score
          </button>
        </form>

        <div className="space-y-2">
          {records.map((r) => {
            const pct = r.maxMarks > 0 ? Math.round((r.marks / r.maxMarks) * 100) : 0;
            const grade = r.grade || computeGradeLabel(r.marks, r.maxMarks);
            return (
              <div
                key={r.id}
                className="flex items-center justify-between gap-3 rounded-xl bg-nova-surfaceAlt/60 px-4 py-2.5 text-xs"
              >
                <div>
                  <p className="font-bold text-white">
                    {r.examTitle} • <span className="text-indigo-300">{r.subjectName}</span>
                  </p>
                  <p className="text-nova-muted">
                    {r.examDateKey} {r.topicNotes ? `• ${r.topicNotes}` : ''}
                  </p>
                </div>
                <div className="flex items-center gap-3">
                  <div className="text-right">
                    <p className="font-bold text-emerald-300">
                      {r.marks}/{r.maxMarks} ({pct}%)
                    </p>
                    <p className="text-[11px] text-nova-muted">Grade {grade}</p>
                  </div>
                  <button
                    type="button"
                    onClick={() => onDeleteRecord(r.id)}
                    className="rounded-lg p-1.5 text-slate-400 hover:bg-rose-500/15 hover:text-rose-300"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>
              </div>
            );
          })}
          {records.length === 0 && (
            <p className="text-xs text-nova-muted">No exam scores logged yet.</p>
          )}
        </div>
      </section>
    </div>
  );
}
