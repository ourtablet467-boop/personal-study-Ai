import { useMemo } from 'react';
import { BarChart3, Clock, Eye, Flame, MonitorSmartphone } from 'lucide-react';
import type { FullProgressAnalytics } from '../lib/analytics';
import { formatMinutesCompact } from '../lib/dateUtils';
import type { StudyBookRecord, StudyLog, StudySubject, UserProfile } from '../lib/models';

interface StatisticsPageProps {
  profile: UserProfile;
  analytics: FullProgressAnalytics;
  subjects: StudySubject[];
  logs: StudyLog[];
  books: StudyBookRecord[];
}

export function StatisticsPage({
  profile,
  analytics,
  subjects,
  logs,
  books
}: StatisticsPageProps) {
  const verifiedTotalMin = useMemo(
    () =>
      logs
        .filter((l) => l.source === 'FOCUS_TIMER')
        .reduce((acc, l) => acc + l.studiedMinutes, 0),
    [logs]
  );

  const subjectDistribution = useMemo(() => {
    const counts = new Map<string, number>();
    logs
      .filter((l) => l.source === 'FOCUS_TIMER')
      .forEach((l) => {
        counts.set(l.subjectName || 'Focused Study', (counts.get(l.subjectName || 'Focused Study') ?? 0) + l.studiedMinutes);
      });
    return Array.from(counts.entries())
      .map(([name, minutes]) => ({ name, minutes }))
      .sort((a, b) => b.minutes - a.minutes);
  }, [logs]);

  const maxSubjectMin = Math.max(1, ...subjectDistribution.map((s) => s.minutes));
  const maxDayMin = Math.max(
    profile.dailyTargetMinutes,
    ...analytics.thirtyDayPoints.map((p) => p.verifiedFocusMinutes + p.manualMinutes),
    60
  );

  return (
    <div className="space-y-6">
      <div>
        <h2 className="flex items-center gap-2 text-2xl font-extrabold text-white">
          <BarChart3 className="h-6 w-6 text-nova-amber" />
          Personal Study Statistics
        </h2>
        <p className="text-sm text-nova-muted">
          Dedicated analytics separation: Verified Focus Timer vs. Manual Logs vs. Observed Device
          Telemetry. (Never merged with Battle Arena.)
        </p>
      </div>

      {/* 4 Stat KPI Cards */}
      <section className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <div className="nova-card p-4">
          <div className="flex items-center justify-between text-xs font-semibold text-nova-amber">
            <span>Verified Today</span>
            <Clock className="h-4 w-4" />
          </div>
          <p className="mt-2 font-mono text-2xl font-extrabold text-white nova-tnum">
            {formatMinutesCompact(analytics.todayVerifiedMinutes)}
          </p>
          <p className="mt-1 text-[11px] text-nova-muted">
            Goal: {profile.dailyTargetMinutes}m ({analytics.consistency7DayPercent}% 7d consistency)
          </p>
        </div>

        <div className="nova-card p-4">
          <div className="flex items-center justify-between text-xs font-semibold text-emerald-300">
            <span>Verified Focus (Week)</span>
            <Flame className="h-4 w-4" />
          </div>
          <p className="mt-2 font-mono text-2xl font-extrabold text-white nova-tnum">
            {formatMinutesCompact(analytics.verifiedStudyMinutesWeek)}
          </p>
          <p className="mt-1 text-[11px] text-nova-muted">
            All-time total: {formatMinutesCompact(verifiedTotalMin)} • {analytics.currentStreakDays}d
            streak
          </p>
        </div>

        <div className="nova-card p-4">
          <div className="flex items-center justify-between text-xs font-semibold text-sky-300">
            <span>Observed Device Study</span>
            <Eye className="h-4 w-4" />
          </div>
          <p className="mt-2 font-mono text-2xl font-extrabold text-white nova-tnum">
            {formatMinutesCompact(analytics.observedStudyMinutesWeek)}
          </p>
          <p className="mt-1 text-[11px] text-nova-muted">
            Deduped Windows + Chrome signals (non-XP)
          </p>
        </div>

        <div className="nova-card p-4">
          <div className="flex items-center justify-between text-xs font-semibold text-rose-300">
            <span>Device Distraction (Week)</span>
            <MonitorSmartphone className="h-4 w-4" />
          </div>
          <p className="mt-2 font-mono text-2xl font-extrabold text-white nova-tnum">
            {formatMinutesCompact(analytics.deviceDistractionMinutesWeek)}
          </p>
          <p className="mt-1 text-[11px] text-nova-muted">
            Today: {analytics.todayDistractionMinutes}m tracked across devices
          </p>
        </div>
      </section>

      {/* 30-Day Verified vs Manual Bar Trend */}
      <section className="nova-card p-5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h3 className="text-base font-bold text-white">30-Day Study Momentum</h3>
            <p className="text-xs text-nova-muted">
              Amber = Verified Focus Timer • Sky = Manual Offline Log
            </p>
          </div>
          <span className="rounded-full bg-nova-surfaceAlt px-3 py-1 text-xs font-semibold text-slate-200">
            {analytics.weeklyDeltaPercent >= 0 ? '+' : ''}
            {analytics.weeklyDeltaPercent}% vs prior week
          </span>
        </div>
        <div className="mt-5 flex h-44 items-end gap-1 border-b border-nova-border pb-1">
          {analytics.thirtyDayPoints.map((pt) => {
            const vH = Math.round((pt.verifiedFocusMinutes / maxDayMin) * 100);
            const mH = Math.round((pt.manualMinutes / maxDayMin) * 100);
            return (
              <div
                key={pt.dateKey}
                className="flex h-full flex-1 flex-col justify-end"
                title={`${pt.dateKey}: ${pt.verifiedFocusMinutes}m verified, ${pt.manualMinutes}m manual`}
              >
                <div className="flex w-full flex-col justify-end gap-[1px]">
                  {pt.manualMinutes > 0 && (
                    <div
                      className="w-full rounded-t-sm bg-sky-400/80"
                      style={{ height: `${Math.max(3, mH * 1.4)}px` }}
                    />
                  )}
                  {pt.verifiedFocusMinutes > 0 ? (
                    <div
                      className="w-full rounded-t-sm bg-nova-amber"
                      style={{ height: `${Math.max(4, vH * 1.4)}px` }}
                    />
                  ) : pt.manualMinutes === 0 ? (
                    <div className="h-[3px] w-full rounded bg-slate-800" />
                  ) : null}
                </div>
              </div>
            );
          })}
        </div>
      </section>

      {/* Subject Distribution & Books Progress */}
      <div className="grid gap-5 lg:grid-cols-2">
        <section className="nova-card space-y-3 p-5">
          <h3 className="text-base font-bold text-white">Subject Time Breakdown</h3>
          {subjectDistribution.map((item) => {
            const pct = Math.round((item.minutes / maxSubjectMin) * 100);
            return (
              <div key={item.name} className="space-y-1">
                <div className="flex justify-between text-xs font-semibold">
                  <span className="text-white">{item.name}</span>
                  <span className="font-mono text-nova-amber nova-tnum">
                    {formatMinutesCompact(item.minutes)}
                  </span>
                </div>
                <div className="h-2 overflow-hidden rounded-full bg-nova-bg">
                  <div className="h-full rounded-full bg-nova-amber" style={{ width: `${pct}%` }} />
                </div>
              </div>
            );
          })}
          {subjectDistribution.length === 0 && (
            <p className="text-xs text-nova-muted">
              Complete Focus Timer sprints across {subjects.length || 'your'} subjects to populate
              subject distributions.
            </p>
          )}
        </section>

        <section className="nova-card space-y-3 p-5">
          <h3 className="text-base font-bold text-white">Textbook &amp; Module Progress ({books.length})</h3>
          {books.map((b) => {
            const pct = Math.min(100, Math.round((b.currentPage / Math.max(1, b.totalPages)) * 100));
            return (
              <div key={b.id} className="nova-card-subtle space-y-1.5 p-3 text-xs">
                <div className="flex justify-between font-semibold">
                  <span className="text-white">{b.title}</span>
                  <span className="font-mono text-emerald-300 nova-tnum">
                    p.{b.currentPage}/{b.totalPages} ({pct}%)
                  </span>
                </div>
                <div className="h-1.5 overflow-hidden rounded-full bg-nova-bg">
                  <div className="h-full rounded-full bg-emerald-400" style={{ width: `${pct}%` }} />
                </div>
              </div>
            );
          })}
          {books.length === 0 && (
            <p className="text-xs text-nova-muted">
              Books added on Home / Study Books sync here automatically.
            </p>
          )}
        </section>
      </div>
    </div>
  );
}
