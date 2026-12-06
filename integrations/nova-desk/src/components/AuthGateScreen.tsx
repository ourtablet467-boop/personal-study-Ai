import { AlertTriangle, CheckCircle2, Lock, ShieldCheck } from 'lucide-react';
import { CANONICAL_DATABASE_ID, CANONICAL_PROJECT_ID } from '../lib/firebase';
import { NovaMascot } from './NovaMascot';

interface AuthGateScreenProps {
  configured: boolean;
  signingIn: boolean;
  error: string | null;
  onSignIn: () => void;
}

export function AuthGateScreen({ configured, signingIn, error, onSignIn }: AuthGateScreenProps) {
  return (
    <div className="flex min-h-screen items-center justify-center bg-nova-bg px-4 py-10">
      <div className="nova-card w-full max-w-xl space-y-6 p-6 sm:p-8">
        <div className="flex items-center gap-4">
          <NovaMascot mood="MOTIVATING" size={64} />
          <div>
            <h1 className="text-2xl font-extrabold tracking-tight text-white">NOVA Desk</h1>
            <p className="text-sm text-nova-muted">
              Desktop &amp; Laptop Academic Accountability Companion
            </p>
          </div>
        </div>

        <div className="grid gap-3 sm:grid-cols-2">
          <div className="nova-card-subtle p-3.5 text-xs">
            <div className="flex items-center gap-2 font-semibold text-emerald-300">
              <CheckCircle2 className="h-4 w-4" /> Same Cloud Identity
            </div>
            <p className="mt-1 leading-relaxed text-nova-muted">
              Shares one Google account and Firestore database with NOVA Mobile, Chrome Extension,
              and Windows Companion.
            </p>
          </div>
          <div className="nova-card-subtle p-3.5 text-xs">
            <div className="flex items-center gap-2 font-semibold text-indigo-300">
              <ShieldCheck className="h-4 w-4" /> Single Authoritative Lease
            </div>
            <p className="mt-1 leading-relaxed text-nova-muted">
              Prevents double-logged Focus Timers across Android and Laptop with clean handoff.
            </p>
          </div>
        </div>

        {!configured ? (
          <div className="space-y-3 rounded-xl border border-amber-500/40 bg-amber-500/10 p-4 text-sm text-amber-100">
            <div className="flex items-center gap-2 font-bold text-amber-300">
              <AlertTriangle className="h-4 w-4 shrink-0" />
              Firebase Web App Configuration Required
            </div>
            <p className="text-xs leading-relaxed text-amber-100/90">
              Copy <code className="rounded bg-black/30 px-1 py-0.5">.env.example</code> to{' '}
              <code className="rounded bg-black/30 px-1 py-0.5">.env</code> inside{' '}
              <code className="rounded bg-black/30 px-1 py-0.5">integrations/nova-desk/</code> and
              fill in <code className="rounded bg-black/30 px-1 py-0.5">VITE_FIREBASE_API_KEY</code>{' '}
              and <code className="rounded bg-black/30 px-1 py-0.5">VITE_FIREBASE_APP_ID</code>{' '}
              from your Firebase Web App in project{' '}
              <code className="rounded bg-black/30 px-1 py-0.5">{CANONICAL_PROJECT_ID}</code>.
            </p>
            <p className="text-[11px] text-amber-200/80">
              Target Firestore DB: <code>{CANONICAL_DATABASE_ID}</code>
            </p>
          </div>
        ) : (
          <div className="space-y-4">
            {error && (
              <div className="rounded-xl border border-rose-500/40 bg-rose-500/15 p-3 text-xs text-rose-200">
                {error}
              </div>
            )}
            <button
              type="button"
              onClick={onSignIn}
              disabled={signingIn}
              className="nova-btn-primary w-full py-3 text-base"
            >
              <Lock className="h-4 w-4" />
              {signingIn ? 'Connecting with Google...' : 'Continue with Google'}
            </button>
            <p className="text-center text-xs text-nova-muted">
              Offline persistence defaults to OFF for shared computers. You can enable &ldquo;Trust
              this device&rdquo; anytime in Settings.
            </p>
          </div>
        )}
      </div>
    </div>
  );
}
