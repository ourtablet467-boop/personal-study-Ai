import { Award, CheckCircle2, Lock, ShieldCheck, Swords } from 'lucide-react';
import type { FullProgressAnalytics } from '../lib/analytics';
import { LEADERBOARD_TIERS, nextTierForXp, tierForXp, type UserProfile } from '../lib/models';

interface RanksPageProps {
  profile: UserProfile;
  analytics: FullProgressAnalytics;
  onOpenBattleArena: () => void;
}

export function RanksPage({ profile, analytics, onOpenBattleArena }: RanksPageProps) {
  const derivedXp = Math.max(
    0,
    profile.xpPoints +
      analytics.verifiedStudyMinutesWeek * 2 +
      analytics.completedTopicsCount * 20
  );
  const currentTier = tierForXp(derivedXp);
  const nextTier = nextTierForXp(derivedXp);
  const span = nextTier ? Math.max(1, nextTier.minXp - currentTier.minXp) : 1;
  const pct = nextTier
    ? Math.min(100, Math.round(((derivedXp - currentTier.minXp) / span) * 100))
    : 100;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-2xl font-extrabold text-white">Real User League Ladder</h2>
          <p className="text-sm text-nova-muted">
            7 verified tiers computed strictly from Focus Timer XP and completed topics.
          </p>
        </div>
        <button type="button" onClick={onOpenBattleArena} className="nova-btn-secondary">
          <Swords className="h-4 w-4 text-violet-300" /> Open AI Pseudo-Rival Arena
        </button>
      </div>

      {/* Standing Card */}
      <section className="nova-card space-y-4 border-amber-500/40 p-6">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-amber-500/20 text-amber-300">
              <Award className="h-6 w-6" />
            </div>
            <div>
              <p className="text-xs font-bold uppercase tracking-wider text-amber-300">
                {currentTier.badgeTag} • Verified Standing
              </p>
              <h3 className="text-xl font-extrabold text-white">
                {profile.displayName} — {currentTier.title} Tier
              </h3>
            </div>
          </div>
          <div className="text-right">
            <p className="text-2xl font-black text-amber-300">{derivedXp.toLocaleString()} XP</p>
            <p className="text-xs text-nova-muted">
              {nextTier
                ? `${(nextTier.minXp - derivedXp).toLocaleString()} XP to ${nextTier.title}`
                : 'Maximum Infinity Tier Reached'}
            </p>
          </div>
        </div>

        <div className="h-3 overflow-hidden rounded-full bg-nova-bg">
          <div
            className="h-full rounded-full bg-gradient-to-r from-amber-500 to-yellow-300 transition-all"
            style={{ width: `${pct}%` }}
          />
        </div>

        <div className="grid gap-3 pt-1 text-xs sm:grid-cols-3">
          <div className="nova-card-subtle p-3">
            <p className="text-nova-muted">Saved Profile XP</p>
            <p className="mt-0.5 text-base font-bold text-white">
              {profile.xpPoints.toLocaleString()} XP
            </p>
          </div>
          <div className="nova-card-subtle p-3">
            <p className="text-nova-muted">Weekly Verified Bonus (2 XP/min)</p>
            <p className="mt-0.5 text-base font-bold text-emerald-300">
              +{(analytics.verifiedStudyMinutesWeek * 2).toLocaleString()} XP
            </p>
          </div>
          <div className="nova-card-subtle p-3">
            <p className="text-nova-muted">Completed Topics Bonus (20 XP/topic)</p>
            <p className="mt-0.5 text-base font-bold text-indigo-300">
              +{(analytics.completedTopicsCount * 20).toLocaleString()} XP
            </p>
          </div>
        </div>
      </section>

      {/* Integrity Notice */}
      <div className="flex items-start gap-3 rounded-xl border border-emerald-500/30 bg-emerald-500/10 p-4 text-xs text-emerald-100">
        <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0 text-emerald-300" />
        <p>
          <strong>Zero Fake Leaderboards:</strong> Observed Windows/Chrome background usage and
          manual study entries never grant league XP, and AI Pseudo Rivals are strictly excluded
          from Real User Rankings.
        </p>
      </div>

      {/* 7-Tier Ladder */}
      <section className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        {LEADERBOARD_TIERS.map((tier) => {
          const unlocked = derivedXp >= tier.minXp;
          const isCurrent = currentTier.id === tier.id;
          return (
            <div
              key={tier.id}
              className={`nova-card p-4 ${
                isCurrent
                  ? 'border-amber-400 bg-amber-500/10'
                  : unlocked
                  ? 'border-emerald-500/30'
                  : 'opacity-70'
              }`}
            >
              <div className="flex items-center justify-between">
                <span className="text-xs font-bold text-nova-muted">{tier.badgeTag}</span>
                {unlocked ? (
                  <CheckCircle2 className="h-4 w-4 text-emerald-400" />
                ) : (
                  <Lock className="h-4 w-4 text-slate-500" />
                )}
              </div>
              <p className="mt-2 text-lg font-extrabold text-white">{tier.title}</p>
              <p className="text-xs text-nova-muted">{tier.minXp.toLocaleString()}+ XP</p>
            </div>
          );
        })}
      </section>
    </div>
  );
}
