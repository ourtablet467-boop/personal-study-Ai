import { useMemo, useState } from 'react';
import { Calendar as CalendarIcon, CheckCircle2, Flag, Plus, Trash2 } from 'lucide-react';
import { todayDateKey } from '../lib/dateUtils';
import type {
  CalendarStudyEvent,
  DDayCountdown,
  StudyLog,
  StudySubject
} from '../lib/models';

interface CalendarPageProps {
  events: CalendarStudyEvent[];
  ddays: DDayCountdown[];
  logs: StudyLog[];
  subjects: StudySubject[];
  onUpsertEvent: (ev: Partial<CalendarStudyEvent> & { title: string; dateKey: string }) => Promise<void>;
  onDeleteEvent: (id: string) => Promise<void>;
  onUpsertDDay: (d: Partial<DDayCountdown> & { title: string; targetDateKey: string }) => Promise<void>;
  onDeleteDDay: (id: string) => Promise<void>;
}

function daysBetween(todayKey: string, targetKey: string): number {
  const t0 = new Date(`${todayKey}T00:00:00`).getTime();
  const t1 = new Date(`${targetKey}T00:00:00`).getTime();
  if (Number.isNaN(t0) || Number.isNaN(t1)) return 0;
  return Math.round((t1 - t0) / 86_400_000);
}

export function CalendarPage({
  events,
  ddays,
  logs,
  subjects,
  onUpsertEvent,
  onDeleteEvent,
  onUpsertDDay,
  onDeleteDDay
}: CalendarPageProps) {
  const today = todayDateKey();
  const [selectedDate, setSelectedDate] = useState(today);
  const [eventTitle, setEventTitle] = useState('');
  const [eventType, setEventType] = useState<CalendarStudyEvent['eventType']>('STUDY_BLOCK');
  const [eventDuration, setEventDuration] = useState(60);

  const [ddayTitle, setDdayTitle] = useState('');
  const [ddayDate, setDdayDate] = useState(today);

  const monthPrefix = selectedDate.slice(0, 7);
  const [year, month] = monthPrefix.split('-').map(Number);

  const monthGridDays = useMemo(() => {
    const daysInMonth = new Date(year, month, 0).getDate();
    const firstWeekday = new Date(year, month - 1, 1).getDay();
    const cells: Array<string | null> = [];
    for (let i = 0; i < firstWeekday; i++) cells.push(null);
    for (let d = 1; d <= daysInMonth; d++) {
      cells.push(`${year}-${String(month).padStart(2, '0')}-${String(d).padStart(2, '0')}`);
    }
    return cells;
  }, [year, month]);

  const logMinutesByDate = useMemo(() => {
    const m = new Map<string, number>();
    logs.forEach((l) => {
      if (l.source === 'FOCUS_TIMER') {
        m.set(l.dateKey, (m.get(l.dateKey) ?? 0) + l.studiedMinutes);
      }
    });
    return m;
  }, [logs]);

  const selectedEvents = useMemo(
    () => events.filter((e) => e.dateKey === selectedDate),
    [events, selectedDate]
  );

  async function addEvent(e: React.FormEvent) {
    e.preventDefault();
    if (!eventTitle.trim()) return;
    await onUpsertEvent({
      title: eventTitle.trim(),
      dateKey: selectedDate,
      eventType,
      durationMinutes: Math.max(15, eventDuration),
      subjectId: subjects[0]?.id ?? '',
      completed: false
    });
    setEventTitle('');
  }

  async function addDDay(e: React.FormEvent) {
    e.preventDefault();
    if (!ddayTitle.trim()) return;
    await onUpsertDDay({
      title: ddayTitle.trim(),
      targetDateKey: ddayDate,
      isPrimary: ddays.length === 0
    });
    setDdayTitle('');
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="flex items-center gap-2 text-2xl font-extrabold text-white">
            <CalendarIcon className="h-6 w-6 text-nova-amber" />
            Study Calendar &amp; Exam D-Days
          </h2>
          <p className="text-sm text-nova-muted">
            Heatmap intensity from verified focus minutes plus synchronized exams, study blocks &amp;
            D-Day countdowns.
          </p>
        </div>
        <input
          type="date"
          value={selectedDate}
          onChange={(e) => setSelectedDate(e.target.value)}
          className="nova-input max-w-[180px]"
        />
      </div>

      {/* D-Day Countdowns Row */}
      <section className="nova-card space-y-3 p-5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h3 className="flex items-center gap-2 text-sm font-bold text-white">
            <Flag className="h-4 w-4 text-nova-amber" /> Exam D-Day Countdowns
          </h3>
          <form onSubmit={addDDay} className="flex flex-wrap items-center gap-2">
            <input
              type="text"
              value={ddayTitle}
              onChange={(e) => setDdayTitle(e.target.value)}
              placeholder="e.g. HSC Final / BUET"
              className="nova-input w-44 py-1.5 text-xs"
            />
            <input
              type="date"
              value={ddayDate}
              onChange={(e) => setDdayDate(e.target.value)}
              className="nova-input w-36 py-1.5 text-xs"
            />
            <button type="submit" className="nova-btn-primary py-1.5 text-xs">
              <Plus className="h-3.5 w-3.5" /> Add D-Day
            </button>
          </form>
        </div>
        <div className="grid gap-2.5 sm:grid-cols-3">
          {ddays.map((d) => {
            const diff = daysBetween(today, d.targetDateKey);
            const badge = diff === 0 ? 'D-DAY' : diff > 0 ? `D-${diff}` : `D+${Math.abs(diff)}`;
            return (
              <div
                key={d.id}
                className="nova-card-subtle flex items-center justify-between px-3.5 py-2.5"
              >
                <div>
                  <p className="font-mono text-sm font-black text-nova-amber nova-tnum">{badge}</p>
                  <p className="text-xs font-semibold text-white">{d.title}</p>
                  <p className="text-[11px] text-nova-muted">{d.targetDateKey}</p>
                </div>
                <button
                  type="button"
                  onClick={() => onDeleteDDay(d.id)}
                  className="rounded-lg p-1.5 text-slate-400 hover:bg-rose-500/15 hover:text-rose-300"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              </div>
            );
          })}
          {ddays.length === 0 && (
            <p className="text-xs text-nova-muted sm:col-span-3">
              No exam D-Day targets yet. Add your primary exam date above.
            </p>
          )}
        </div>
      </section>

      {/* Month Heatmap Calendar + Selected Day Agenda */}
      <div className="grid gap-5 lg:grid-cols-12">
        <section className="nova-card p-5 lg:col-span-7">
          <h3 className="mb-3 text-sm font-bold text-white">
            {monthPrefix} • Daily Verified Focus Heatmap
          </h3>
          <div className="mb-2 grid grid-cols-7 gap-1.5 text-center text-[11px] font-bold text-nova-muted">
            {['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'].map((w) => (
              <span key={w}>{w}</span>
            ))}
          </div>
          <div className="grid grid-cols-7 gap-1.5">
            {monthGridDays.map((key, idx) => {
              if (!key) return <div key={`blank_${idx}`} />;
              const mins = logMinutesByDate.get(key) ?? 0;
              const dayEvents = events.filter((e) => e.dateKey === key).length;
              const isSelected = key === selectedDate;
              const heatCls =
                mins >= 240
                  ? 'bg-nova-amber/40 border-nova-amber/60'
                  : mins >= 120
                  ? 'bg-nova-amber/25 border-nova-amber/40'
                  : mins > 0
                  ? 'bg-nova-amber/10 border-nova-amber/25'
                  : 'bg-nova-surfaceAlt/60 border-nova-border/60';
              return (
                <button
                  key={key}
                  type="button"
                  onClick={() => setSelectedDate(key)}
                  className={`flex min-h-[54px] flex-col items-start justify-between rounded-xl border p-1.5 text-left transition ${heatCls} ${
                    isSelected ? 'ring-2 ring-nova-amber' : ''
                  }`}
                >
                  <span className="text-xs font-bold text-white">{Number(key.slice(-2))}</span>
                  <span className="text-[10px] font-semibold text-nova-muted nova-tnum">
                    {mins > 0 ? `${Math.round((mins / 60) * 10) / 10}h` : dayEvents > 0 ? `${dayEvents}•` : ''}
                  </span>
                </button>
              );
            })}
          </div>
        </section>

        <section className="nova-card space-y-4 p-5 lg:col-span-5">
          <h3 className="text-sm font-bold text-white">Agenda for {selectedDate}</h3>
          <form onSubmit={addEvent} className="space-y-2.5">
            <input
              type="text"
              value={eventTitle}
              onChange={(e) => setEventTitle(e.target.value)}
              placeholder="Schedule study block, quiz or exam..."
              className="nova-input"
              required
            />
            <div className="flex gap-2">
              <select
                value={eventType}
                onChange={(e) => setEventType(e.target.value as CalendarStudyEvent['eventType'])}
                className="nova-input"
              >
                <option value="STUDY_BLOCK">Study Block</option>
                <option value="EXAM">Exam</option>
                <option value="DEADLINE">Deadline</option>
                <option value="REMINDER">Reminder</option>
              </select>
              <input
                type="number"
                min={15}
                max={360}
                value={eventDuration}
                onChange={(e) => setEventDuration(Number(e.target.value) || 60)}
                className="nova-input w-24"
              />
              <button type="submit" className="nova-btn-primary shrink-0">
                <Plus className="h-4 w-4" />
              </button>
            </div>
          </form>

          <div className="space-y-2">
            {selectedEvents.map((ev) => (
              <div
                key={ev.id}
                className="nova-card-subtle flex items-center justify-between gap-2 px-3 py-2.5 text-xs"
              >
                <button
                  type="button"
                  onClick={() => onUpsertEvent({ ...ev, completed: !ev.completed })}
                  className="flex min-w-0 flex-1 items-center gap-2.5 text-left"
                >
                  <CheckCircle2
                    className={`h-4 w-4 shrink-0 ${
                      ev.completed ? 'text-emerald-400' : 'text-nova-muted'
                    }`}
                  />
                  <div className="min-w-0">
                    <p
                      className={`truncate font-semibold ${
                        ev.completed ? 'text-nova-muted line-through' : 'text-white'
                      }`}
                    >
                      {ev.title}
                    </p>
                    <p className="text-[11px] text-nova-muted">
                      {ev.eventType.replace('_', ' ')} • {ev.durationMinutes}m
                    </p>
                  </div>
                </button>
                <button
                  type="button"
                  onClick={() => onDeleteEvent(ev.id)}
                  className="rounded-lg p-1.5 text-slate-400 hover:text-rose-300"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              </div>
            ))}
            {selectedEvents.length === 0 && (
              <p className="text-xs text-nova-muted">No scheduled blocks for {selectedDate}.</p>
            )}
          </div>
        </section>
      </div>
    </div>
  );
}
