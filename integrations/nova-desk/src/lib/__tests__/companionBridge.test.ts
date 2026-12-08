import { beforeEach, describe, expect, it, vi } from 'vitest';
import {
  adoptCompanionIdentity,
  getAdoptedCompanionDeviceId,
  getAdoptedCompanionDeviceName,
  getBridgeToken,
  listCompanionAiSlots,
  probeCompanionHealth,
  routeCompanionAiPrompt,
  setBridgeToken
} from '../companionBridge';

describe('NOVA Desk Windows Companion Bridge Client', () => {
  beforeEach(() => {
    window.sessionStorage.clear();
    window.localStorage.clear();
    vi.restoreAllMocks();
  });

  it('stores bridge bearer token in sessionStorage only and adopts physical Windows deviceId', () => {
    setBridgeToken('secret_bearer_token_abc');
    expect(getBridgeToken()).toBe('secret_bearer_token_abc');
    expect(window.localStorage.getItem('nova_desk_bridge_token')).toBeNull();

    adoptCompanionIdentity('nova_win_hp6489', 'HP EliteBook G6');
    expect(getAdoptedCompanionDeviceId()).toBe('nova_win_hp6489');
    expect(getAdoptedCompanionDeviceName()).toBe('HP EliteBook G6');
  });

  it('probes companion /v1/health and adopts identity automatically', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(
        JSON.stringify({
          ok: true,
          agentVersion: '1.2.0',
          deviceId: 'nova_win_unified_1',
          deviceName: 'HP EliteBook G6',
          lanHost: '192.168.1.42',
          lanPort: 47832
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } }
      )
    );

    const health = await probeCompanionHealth('http://127.0.0.1:47831', 1500);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(health?.deviceId).toBe('nova_win_unified_1');
    expect(getAdoptedCompanionDeviceId()).toBe('nova_win_unified_1');
  });

  it('forwards bearer header to /v1/ai/slots and /v1/ai/route without touching localStorage', async () => {
    setBridgeToken('tok_123');
    const fetchMock = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ ok: true, maxSlots: 10, slots: [{ slotId: 's1', modelName: 'gemini-2.5-flash' }] }), {
          status: 200
        })
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ ok: true, usedSlotId: 's1', text: 'Plan PhysicsVectors next.' }), {
          status: 200
        })
      );

    const listRes = await listCompanionAiSlots(undefined, 'http://127.0.0.1:47831');
    expect(listRes.ok).toBe(true);
    expect(listRes.maxSlots).toBe(10);
    expect(listRes.slots[0].slotId).toBe('s1');

    const routeRes = await routeCompanionAiPrompt({ prompt: 'Suggest next topic', task: 'chat' });
    expect(routeRes.ok).toBe(true);
    expect(routeRes.usedSlotId).toBe('s1');
    expect(fetchMock.mock.calls[0]?.[1]?.headers).toMatchObject({
      Authorization: 'Bearer tok_123'
    });
  });
});
