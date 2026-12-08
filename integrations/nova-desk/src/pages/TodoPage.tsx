import { useMemo, useState } from 'react';
import { CheckCircle2, Circle, Plus, Trash2 } from 'lucide-react';
import { todayDateKey } from '../lib/dateUtils';
import type { StudySubject, TodoItem } from '../lib/models';

interface TodoPageProps {
  todos: TodoItem[];
  subjects: StudySubject[];
  onUpsertTodo: (item: Partial<TodoItem> & { title: string }) => Promise<void>;
  onDeleteTodo: (todoId: string) => Promise<void>;
}

export function TodoPage({ todos, subjects, onUpsertTodo, onDeleteTodo }: TodoPageProps) {
  const [title, setTitle] = useState('');
  const [subjectId, setSubjectId] = useState(subjects[0]?.id ?? '');
  const [dueDateKey, setDueDateKey] = useState(todayDateKey());
  const [priority, setPriority] = useState(1);
  const [filterMode, setFilterMode] = useState<'ALL' | 'OPEN' | 'DONE'>('ALL');
  const [saving, setSaving] = useState(false);

  const filtered = useMemo(() => {
    const base =
      filterMode === 'OPEN'
        ? todos.filter((t) => !t.completed)
        : filterMode === 'DONE'
        ? todos.filter((t) => t.completed)
        : todos;
    return [...base].sort((a, b) => {
      if (a.completed !== b.completed) return a.completed ? 1 : -1;
      if (a.priority !== b.priority) return b.priority - a.priority;
      return b.updatedAtMs - a.updatedAtMs;
    });
  }, [todos, filterMode]);

  const completedCount = todos.filter((t) => t.completed).length;

  async function handleAdd(e: React.FormEvent) {
    e.preventDefault();
    const clean = title.trim();
    if (!clean) return;
    setSaving(true);
    try {
      const sub = subjects.find((s) => s.id === subjectId);
      await onUpsertTodo({
        title: clean,
        subjectId: sub?.id ?? '',
        subjectName: sub?.name ?? 'General',
        dueDateKey: dueDateKey || todayDateKey(),
        priority,
        completed: false
      });
      setTitle('');
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-2xl font-extrabold text-white">Subject To-Do Tasks</h2>
          <p className="text-sm text-nova-muted">
            Bidirectionally synced across Android tablet &amp; HP EliteBook G6 ({completedCount}/
            {todos.length} completed).
          </p>
        </div>
        <div className="flex gap-1.5 rounded-xl border border-nova-border bg-nova-surface p-1">
          {(['ALL', 'OPEN', 'DONE'] as const).map((m) => (
            <button
              key={m}
              type="button"
              onClick={() => setFilterMode(m)}
              className={`rounded-lg px-3 py-1.5 text-xs font-bold ${
                filterMode === m
                  ? 'bg-nova-amber text-[#140B03]'
                  : 'text-nova-muted hover:text-white'
              }`}
            >
              {m}
            </button>
          ))}
        </div>
      </div>

      {/* Add To-Do Form */}
      <form onSubmit={handleAdd} className="nova-card grid gap-3 p-4 sm:grid-cols-12">
        <input
          type="text"
          value={title}
          onChange={(e) => setTitle(e.target.value)}
          placeholder="Add chapter drill, past-paper set, or revision task..."
          className="nova-input sm:col-span-5"
          required
        />
        <select
          value={subjectId}
          onChange={(e) => setSubjectId(e.target.value)}
          className="nova-input sm:col-span-3"
        >
          <option value="">General Study</option>
          {subjects.map((s) => (
            <option key={s.id} value={s.id}>
              {s.name}
            </option>
          ))}
        </select>
        <input
          type="date"
          value={dueDateKey}
          onChange={(e) => setDueDateKey(e.target.value)}
          className="nova-input sm:col-span-2"
        />
        <div className="flex gap-2 sm:col-span-2">
          <select
            value={priority}
            onChange={(e) => setPriority(Number(e.target.value))}
            className="nova-input w-20"
            aria-label="Task priority"
          >
            <option value={1}>P1</option>
            <option value={2}>P2</option>
            <option value={3}>P3</option>
          </select>
          <button type="submit" disabled={saving || !title.trim()} className="nova-btn-primary shrink-0">
            <Plus className="h-4 w-4" />
          </button>
        </div>
      </form>

      {/* To-Do List */}
      <div className="space-y-2.5">
        {filtered.map((item) => (
          <div
            key={item.id}
            className={`nova-card flex items-center justify-between gap-3 px-4 py-3 ${
              item.completed ? 'opacity-65' : ''
            }`}
          >
            <button
              type="button"
              onClick={() =>
                onUpsertTodo({
                  ...item,
                  completed: !item.completed,
                  completedAtMs: !item.completed ? Date.now() : 0
                })
              }
              className="flex min-w-0 flex-1 items-center gap-3 text-left"
            >
              {item.completed ? (
                <CheckCircle2 className="h-5 w-5 shrink-0 text-emerald-400" />
              ) : (
                <Circle className="h-5 w-5 shrink-0 text-nova-amber" />
              )}
              <div className="min-w-0">
                <p
                  className={`truncate text-sm font-semibold ${
                    item.completed ? 'text-nova-muted line-through' : 'text-white'
                  }`}
                >
                  {item.title}
                </p>
                <p className="text-xs text-nova-muted">
                  {item.subjectName || 'General'} • Due {item.dueDateKey || 'Anytime'} • Priority P
                  {item.priority}
                </p>
              </div>
            </button>
            <button
              type="button"
              onClick={() => onDeleteTodo(item.id)}
              className="rounded-lg p-2 text-slate-400 hover:bg-rose-500/15 hover:text-rose-300"
              aria-label={`Delete ${item.title}`}
            >
              <Trash2 className="h-4 w-4" />
            </button>
          </div>
        ))}
        {filtered.length === 0 && (
          <div className="nova-card p-8 text-center text-sm text-nova-muted">
            No tasks in this view. Add a study To-Do above to sync it instantly to your tablet.
          </div>
        )}
      </div>
    </div>
  );
}
