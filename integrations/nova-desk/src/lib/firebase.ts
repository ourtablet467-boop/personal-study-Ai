import { initializeApp, getApps, type FirebaseApp } from 'firebase/app';
import {
  getAuth,
  GoogleAuthProvider,
  signInWithPopup,
  signInWithRedirect,
  signOut,
  type Auth,
  type User
} from 'firebase/auth';
import {
  clearIndexedDbPersistence,
  initializeFirestore,
  memoryLocalCache,
  persistentLocalCache,
  persistentMultipleTabManager,
  terminate,
  type Firestore
} from 'firebase/firestore';

export const CANONICAL_PROJECT_ID = 'gen-lang-client-0652941312';
export const CANONICAL_DATABASE_ID =
  'ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31';

const TRUST_DEVICE_KEY = 'nova_desk_trust_device';
const DEVICE_ID_KEY = 'nova_desk_device_id';
const DEVICE_NAME_KEY = 'nova_desk_device_name';

export function isTrustedDeviceEnabled(): boolean {
  try {
    return window.localStorage.getItem(TRUST_DEVICE_KEY) === 'true';
  } catch {
    return false;
  }
}

export function setTrustedDeviceEnabled(enabled: boolean): void {
  try {
    if (enabled) {
      window.localStorage.setItem(TRUST_DEVICE_KEY, 'true');
    } else {
      window.localStorage.removeItem(TRUST_DEVICE_KEY);
    }
  } catch {
    // ignore storage failures
  }
}

export function getFirebaseEnvConfig() {
  return {
    apiKey: (import.meta.env.VITE_FIREBASE_API_KEY as string | undefined)?.trim() ?? '',
    authDomain:
      (import.meta.env.VITE_FIREBASE_AUTH_DOMAIN as string | undefined)?.trim() ||
      `${CANONICAL_PROJECT_ID}.firebaseapp.com`,
    projectId:
      (import.meta.env.VITE_FIREBASE_PROJECT_ID as string | undefined)?.trim() ||
      CANONICAL_PROJECT_ID,
    storageBucket:
      (import.meta.env.VITE_FIREBASE_STORAGE_BUCKET as string | undefined)?.trim() ||
      `${CANONICAL_PROJECT_ID}.firebasestorage.app`,
    messagingSenderId:
      (import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID as string | undefined)?.trim() ||
      '857057040908',
    appId: (import.meta.env.VITE_FIREBASE_APP_ID as string | undefined)?.trim() ?? '',
    databaseId:
      (import.meta.env.VITE_FIREBASE_DATABASE_ID as string | undefined)?.trim() ||
      CANONICAL_DATABASE_ID
  };
}

export function isFirebaseConfigured(): boolean {
  const cfg = getFirebaseEnvConfig();
  return Boolean(cfg.apiKey && cfg.appId && cfg.projectId);
}

let cachedApp: FirebaseApp | null = null;
let cachedAuth: Auth | null = null;
let cachedDb: Firestore | null = null;

export function getFirebaseClients(): { app: FirebaseApp; auth: Auth; db: Firestore } | null {
  if (!isFirebaseConfigured()) return null;
  if (cachedApp && cachedAuth && cachedDb) {
    return { app: cachedApp, auth: cachedAuth, db: cachedDb };
  }
  const cfg = getFirebaseEnvConfig();
  const app =
    getApps().length > 0
      ? getApps()[0]
      : initializeApp({
          apiKey: cfg.apiKey,
          authDomain: cfg.authDomain,
          projectId: cfg.projectId,
          storageBucket: cfg.storageBucket,
          messagingSenderId: cfg.messagingSenderId,
          appId: cfg.appId
        });
  const auth = getAuth(app);
  const trusted = isTrustedDeviceEnabled();
  const db = initializeFirestore(
    app,
    {
      localCache: trusted
        ? persistentLocalCache({ tabManager: persistentMultipleTabManager() })
        : memoryLocalCache()
    },
    cfg.databaseId
  );

  cachedApp = app;
  cachedAuth = auth;
  cachedDb = db;
  return { app, auth, db };
}

export async function signInWithGoogleDesk(): Promise<User | null> {
  const clients = getFirebaseClients();
  if (!clients) {
    throw new Error('Firebase Web App environment variables are not configured yet.');
  }
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });
  try {
    const res = await signInWithPopup(clients.auth, provider);
    return res.user;
  } catch (err: unknown) {
    const code = (err as { code?: string })?.code ?? '';
    if (
      code === 'auth/popup-blocked' ||
      code === 'auth/cancelled-popup-request' ||
      code === 'auth/operation-not-supported-in-this-environment'
    ) {
      await signInWithRedirect(clients.auth, provider);
      return null;
    }
    throw err;
  }
}

export interface SignOutPurgeOptions {
  preserveOfflineQueueForUid?: string | null;
}

export function purgeDeskLocalStorageOnSignOut(
  storage: Pick<Storage, 'length' | 'key' | 'removeItem'> | undefined,
  options?: SignOutPurgeOptions
): void {
  if (!storage) return;
  const preserveKey = options?.preserveOfflineQueueForUid
    ? `nova_desk_offline_queue_${options.preserveOfflineQueueForUid}`
    : null;
  const keysToRemove: string[] = [];
  for (let i = 0; i < storage.length; i++) {
    const k = storage.key(i);
    if (k && k.startsWith('nova_desk_') && k !== DEVICE_ID_KEY && k !== preserveKey) {
      keysToRemove.push(k);
    }
  }
  keysToRemove.forEach((k) => storage.removeItem(k));
}

export async function signOutAndPurgeLocalData(options?: SignOutPurgeOptions): Promise<void> {
  const clients = getFirebaseClients();
  if (clients) {
    try {
      await signOut(clients.auth);
    } catch {
      // continue cleanup
    }
    try {
      await terminate(clients.db);
      await clearIndexedDbPersistence(clients.db);
    } catch {
      // ignore if already memory-only
    }
    cachedDb = null;
  }
  try {
    if ('serviceWorker' in navigator && navigator.serviceWorker.controller) {
      navigator.serviceWorker.controller.postMessage({ type: 'PURGE_CACHES' });
    }
  } catch {
    // ignore SW purge errors
  }
  try {
    purgeDeskLocalStorageOnSignOut(window.localStorage, options);
  } catch {
    // ignore
  }
}

export function getLocalDeviceId(): string {
  try {
    const companionId = window.localStorage.getItem('nova_desk_companion_device_id');
    if (companionId && /^[a-zA-Z0-9_\-.]{6,120}$/.test(companionId)) {
      return companionId;
    }
    const existing = window.localStorage.getItem(DEVICE_ID_KEY);
    if (existing && /^[a-zA-Z0-9_\-.]{6,120}$/.test(existing)) {
      return existing;
    }
    const generated = `desk_${crypto.randomUUID().replace(/-/g, '').slice(0, 16)}`;
    window.localStorage.setItem(DEVICE_ID_KEY, generated);
    return generated;
  } catch {
    return 'desk_web_session';
  }
}

export function getLocalDeviceName(): string {
  try {
    const companionName = window.localStorage.getItem('nova_desk_companion_device_name');
    if (companionName && companionName.trim()) return companionName.trim().slice(0, 80);
    const saved = window.localStorage.getItem(DEVICE_NAME_KEY);
    if (saved && saved.trim()) return saved.trim().slice(0, 80);
  } catch {
    // ignore
  }
  const ua = typeof navigator !== 'undefined' ? navigator.userAgent : '';
  const os = ua.includes('Windows')
    ? 'Windows'
    : ua.includes('Mac')
    ? 'macOS'
    : ua.includes('Linux')
    ? 'Linux'
    : 'Desktop';
  const browser = ua.includes('Edg')
    ? 'Edge'
    : ua.includes('Chrome')
    ? 'Chrome'
    : ua.includes('Firefox')
    ? 'Firefox'
    : 'Browser';
  return `NOVA Desk (${browser} on ${os})`.slice(0, 80);
}

export function setLocalDeviceNameCache(name: string): void {
  try {
    const clean = name.trim().slice(0, 80);
    if (clean) window.localStorage.setItem(DEVICE_NAME_KEY, clean);
  } catch {
    // ignore
  }
}
