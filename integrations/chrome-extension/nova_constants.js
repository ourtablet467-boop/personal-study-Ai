export const NOVA_PROJECT_ID = "gen-lang-client-0652941312";
export const NOVA_DATABASE_ID = "ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31";
export const NATIVE_BRIDGE_HOST = "com.nova.local_bridge";
export const EXTENSION_APP_VERSION = "1.1.0";
export const MAX_SEGMENT_DELTA_SEC = 300;
export const IDLE_THRESHOLD_SECONDS = 60;
export const BYPASS_DURATION_MS = 120_000;

export const DEFAULT_RULES = [
  { domain: "scholar.google.com", category: "STUDY", shieldBlocked: false },
  { domain: "coursera.org", category: "STUDY", shieldBlocked: false },
  { domain: "khanacademy.org", category: "STUDY", shieldBlocked: false },
  { domain: "arxiv.org", category: "STUDY", shieldBlocked: false },
  { domain: "notion.so", category: "PRODUCTIVE", shieldBlocked: false },
  { domain: "docs.google.com", category: "PRODUCTIVE", shieldBlocked: false },
  // YouTube is intentionally NEUTRAL and unblocked by default so study lectures stay accessible.
  { domain: "youtube.com", category: "NEUTRAL", shieldBlocked: false },
  { domain: "reddit.com", category: "DISTRACTION", shieldBlocked: true },
  { domain: "tiktok.com", category: "BLOCKED", shieldBlocked: true },
  { domain: "instagram.com", category: "DISTRACTION", shieldBlocked: true },
  { domain: "x.com", category: "DISTRACTION", shieldBlocked: true }
];
