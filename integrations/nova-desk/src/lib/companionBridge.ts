/**
 * Windows Companion localhost HTTP bridge client (`http://127.0.0.1:47831`) +
 * WebCrypto P-256 identity helper for browser-only sessions.
 *
 * Security boundaries:
 * - Zero Gemini/OpenAI/Groq API keys are ever persisted in browser `localStorage` or Firestore.
 * - On HP EliteBook G6, AI API keys live encrypted inside Windows DPAPI (`ai_key_<slotId>`) via
 *   LocalBridgeServer, and NOVA Desk adopts the Windows physical `deviceId` so Windows Companion,
 *   Chrome Extension, and NOVA Desk form one unified device node.
 */

export const COMPANION_BRIDGE_URL = 'http://127.0.0.1:47831';
const BRIDGE_TOKEN_SESSION_KEY = 'nova_desk_bridge_token';
const COMPANION_DEVICE_ID_KEY = 'nova_desk_companion_device_id';
const COMPANION_DEVICE_NAME_KEY = 'nova_desk_companion_device_name';
const WEB_CRYPTO_PRIV_KEY = 'nova_desk_ecdsa_pkcs8';
const WEB_CRYPTO_PUB_KEY = 'nova_desk_ecdsa_spki';

export interface CompanionHealthInfo {
  ok: boolean;
  agentVersion: string;
  deviceId: string;
  deviceName: string;
  lanHost: string;
  lanPort: number;
}

export interface CompanionIdentityInfo extends CompanionHealthInfo {
  physicalDeviceKey: string;
  publicKeyBase64: string;
  fingerprint: string;
  storageBackend: string;
  monitoringPaused: boolean;
  activeUserId: string;
}

export interface BridgeAiSlotMeta {
  slotId: string;
  slotIndex: number;
  label: string;
  providerKind: 'GEMINI' | 'OPENAI_COMPATIBLE' | 'GROQ_COMPATIBLE' | 'OPENROUTER';
  modelName: string;
  baseUrl: string;
  enabled: boolean;
  priorityOrder: number;
  assignedTasks: string[];
  hasStoredKey: boolean;
  maskedKeyPreview: string;
  projectGroupTag: string;
  cooldownUntilMs: number;
  lastError: string;
  successCount: number;
  failureCount: number;
}

export interface BridgeAiRouteResult {
  ok: boolean;
  text?: string;
  usedSlotId?: string;
  usedModel?: string;
  providerKind?: string;
  error?: string;
  attempts?: Array<{ slotId: string; error: string; quota?: boolean }>;
}

export function getBridgeToken(): string {
  try {
    return window.sessionStorage.getItem(BRIDGE_TOKEN_SESSION_KEY) ?? '';
  } catch {
    return '';
  }
}

export function setBridgeToken(token: string): void {
  try {
    const clean = token.trim();
    if (clean) {
      window.sessionStorage.setItem(BRIDGE_TOKEN_SESSION_KEY, clean);
    } else {
      window.sessionStorage.removeItem(BRIDGE_TOKEN_SESSION_KEY);
    }
  } catch {
    // ignore storage limits
  }
}

export function getAdoptedCompanionDeviceId(): string | null {
  try {
    const id = window.localStorage.getItem(COMPANION_DEVICE_ID_KEY);
    return id && /^[a-zA-Z0-9_\-.]{6,120}$/.test(id) ? id : null;
  } catch {
    return null;
  }
}

export function getAdoptedCompanionDeviceName(): string | null {
  try {
    const name = window.localStorage.getItem(COMPANION_DEVICE_NAME_KEY);
    return name && name.trim() ? name.trim() : null;
  } catch {
    return null;
  }
}

export function adoptCompanionIdentity(deviceId: string, deviceName: string): void {
  try {
    if (deviceId && /^[a-zA-Z0-9_\-.]{6,120}$/.test(deviceId)) {
      window.localStorage.setItem(COMPANION_DEVICE_ID_KEY, deviceId);
    }
    if (deviceName && deviceName.trim()) {
      window.localStorage.setItem(COMPANION_DEVICE_NAME_KEY, deviceName.trim().slice(0, 80));
    }
  } catch {
    // ignore storage errors
  }
}

function authHeaders(token?: string): Record<string, string> {
  const active = (token ?? getBridgeToken()).trim();
  return active
    ? {
        Authorization: `Bearer ${active}`,
        'Content-Type': 'application/json'
      }
    : { 'Content-Type': 'application/json' };
}

export async function probeCompanionHealth(
  bridgeUrl = COMPANION_BRIDGE_URL,
  timeoutMs = 1500
): Promise<CompanionHealthInfo | null> {
  const ctrl = new AbortController();
  const timer = window.setTimeout(() => ctrl.abort(), timeoutMs);
  try {
    const resp = await fetch(`${bridgeUrl}/v1/health`, {
      method: 'GET',
      signal: ctrl.signal
    });
    if (!resp.ok) return null;
    const data = (await resp.json()) as CompanionHealthInfo;
    if (data?.ok && data.deviceId) {
      adoptCompanionIdentity(data.deviceId, data.deviceName);
      return data;
    }
    return null;
  } catch {
    return null;
  } finally {
    window.clearTimeout(timer);
  }
}

export async function fetchCompanionIdentity(
  token?: string,
  bridgeUrl = COMPANION_BRIDGE_URL
): Promise<CompanionIdentityInfo | null> {
  try {
    const resp = await fetch(`${bridgeUrl}/v1/identity`, {
      method: 'GET',
      headers: authHeaders(token)
    });
    if (!resp.ok) return null;
    const data = (await resp.json()) as CompanionIdentityInfo;
    if (data?.ok && data.deviceId) {
      adoptCompanionIdentity(data.deviceId, data.deviceName);
      return data;
    }
    return null;
  } catch {
    return null;
  }
}

export async function listCompanionAiSlots(
  token?: string,
  bridgeUrl = COMPANION_BRIDGE_URL
): Promise<{ ok: boolean; slots: BridgeAiSlotMeta[]; maxSlots: number; error?: string }> {
  try {
    const resp = await fetch(`${bridgeUrl}/v1/ai/slots`, {
      method: 'GET',
      headers: authHeaders(token)
    });
    const data = (await resp.json()) as {
      ok?: boolean;
      slots?: BridgeAiSlotMeta[];
      maxSlots?: number;
      error?: string;
    };
    if (!resp.ok || !data.ok) {
      return { ok: false, slots: [], maxSlots: 10, error: data.error || `HTTP ${resp.status}` };
    }
    return { ok: true, slots: data.slots ?? [], maxSlots: data.maxSlots ?? 10 };
  } catch (err) {
    return {
      ok: false,
      slots: [],
      maxSlots: 10,
      error: (err as Error).message || 'Companion bridge unreachable'
    };
  }
}

export async function upsertCompanionAiSlot(
  payload: {
    slotId?: string;
    slotIndex?: number;
    label: string;
    providerKind: 'GEMINI' | 'OPENAI_COMPATIBLE' | 'GROQ_COMPATIBLE' | 'OPENROUTER';
    modelName: string;
    baseUrl?: string;
    apiKey?: string;
    enabled?: boolean;
    priorityOrder?: number;
    assignedTasks?: string[];
    projectGroupTag?: string;
  },
  token?: string,
  bridgeUrl = COMPANION_BRIDGE_URL
): Promise<{ ok: boolean; slot?: BridgeAiSlotMeta; error?: string }> {
  try {
    const resp = await fetch(`${bridgeUrl}/v1/ai/slots`, {
      method: 'POST',
      headers: authHeaders(token),
      body: JSON.stringify(payload)
    });
    const data = (await resp.json()) as { ok?: boolean; slot?: BridgeAiSlotMeta; error?: string };
    return {
      ok: Boolean(resp.ok && data.ok),
      slot: data.slot,
      error: data.error
    };
  } catch (err) {
    return { ok: false, error: (err as Error).message || 'Failed to save DPAPI slot' };
  }
}

export async function deleteCompanionAiSlot(
  slotId: string,
  token?: string,
  bridgeUrl = COMPANION_BRIDGE_URL
): Promise<boolean> {
  try {
    const resp = await fetch(`${bridgeUrl}/v1/ai/slots/${encodeURIComponent(slotId)}`, {
      method: 'DELETE',
      headers: authHeaders(token)
    });
    return resp.ok;
  } catch {
    return false;
  }
}

export async function routeCompanionAiPrompt(
  params: { prompt: string; task?: string; preferredSlotId?: string },
  token?: string,
  bridgeUrl = COMPANION_BRIDGE_URL
): Promise<BridgeAiRouteResult> {
  try {
    const resp = await fetch(`${bridgeUrl}/v1/ai/route`, {
      method: 'POST',
      headers: authHeaders(token),
      body: JSON.stringify(params)
    });
    return (await resp.json()) as BridgeAiRouteResult;
  } catch (err) {
    return { ok: false, error: (err as Error).message || 'Companion AI router unreachable' };
  }
}

function bytesToBase64(buf: ArrayBuffer): string {
  const bytes = new Uint8Array(buf);
  let binary = '';
  for (let i = 0; i < bytes.byteLength; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary);
}

function base64ToBytes(b64: string): Uint8Array {
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) {
    out[i] = bin.charCodeAt(i);
  }
  return out;
}

/**
 * Provides a genuine WebCrypto ECDSA P-256 keypair + signature for browser-initiated Owner Vault
 * challenge claims (`vaultId|inviteCode|challengeNonce|deviceId`) when Companion bridge isn't supplying a key.
 */
export async function getOrCreateBrowserEcdsaIdentity(): Promise<{
  publicKeyBase64: string;
  signProof: (input: string) => Promise<string>;
}> {
  const subtle = globalThis.crypto?.subtle;
  if (!subtle) {
    throw new Error('WebCrypto subtle API unavailable in this browser context.');
  }

  const storedPriv = window.localStorage.getItem(WEB_CRYPTO_PRIV_KEY);
  const storedPub = window.localStorage.getItem(WEB_CRYPTO_PUB_KEY);
  if (storedPriv && storedPub) {
    const privKey = await subtle.importKey(
      'pkcs8',
      base64ToBytes(storedPriv).buffer as ArrayBuffer,
      { name: 'ECDSA', namedCurve: 'P-256' },
      false,
      ['sign']
    );
    return {
      publicKeyBase64: storedPub,
      signProof: async (input: string) => {
        const sig = await subtle.sign(
          { name: 'ECDSA', hash: 'SHA-256' },
          privKey,
          new TextEncoder().encode(input)
        );
        return bytesToBase64(sig);
      }
    };
  }

  const pair = await subtle.generateKey(
    { name: 'ECDSA', namedCurve: 'P-256' },
    true,
    ['sign', 'verify']
  );
  const spki = bytesToBase64(await subtle.exportKey('spki', pair.publicKey));
  const pkcs8 = bytesToBase64(await subtle.exportKey('pkcs8', pair.privateKey));
  window.localStorage.setItem(WEB_CRYPTO_PUB_KEY, spki);
  window.localStorage.setItem(WEB_CRYPTO_PRIV_KEY, pkcs8);

  return {
    publicKeyBase64: spki,
    signProof: async (input: string) => {
      const sig = await subtle.sign(
        { name: 'ECDSA', hash: 'SHA-256' },
        pair.privateKey,
        new TextEncoder().encode(input)
      );
      return bytesToBase64(sig);
    }
  };
}
