import { describe, it } from "node:test";
import assert from "node:assert/strict";
import {
  buildDeviceRegistrationDoc,
  buildDnrDynamicRules,
  buildFirestoreActivityEventDoc,
  capSegmentElapsedSeconds,
  classifyDomain,
  extractHostname,
  syncWindowsNativeBridge
} from "../core_logic.js";

describe("NOVA Chrome Extension Core Logic", () => {
  it("extracts clean hostnames only for http/https URLs", () => {
    assert.equal(extractHostname("https://www.khanacademy.org/math"), "khanacademy.org");
    assert.equal(extractHostname("chrome://extensions"), null);
    assert.equal(extractHostname("file:///tmp/test.html"), null);
  });

  it("keeps youtube.com neutral and unblocked by default unless user overrides", () => {
    const defaultYt = classifyDomain("www.youtube.com", []);
    assert.equal(defaultYt.category, "NEUTRAL");
    assert.equal(defaultYt.shieldBlocked, false);

    const rules = buildDnrDynamicRules({
      customRules: [],
      focusShieldActive: true,
      monitoringPaused: false
    });
    assert.equal(
      rules.some((r) => r.condition.urlFilter.includes("youtube.com")),
      false
    );
    assert.equal(
      rules.some((r) => r.condition.urlFilter.includes("tiktok.com")),
      true
    );

    const customYt = classifyDomain("youtube.com", [
      { domain: "youtube.com", category: "BLOCKED", shieldBlocked: true }
    ]);
    assert.equal(customYt.shieldBlocked, true);
  });

  it("clears DNR blocking rules during active 2-minute bypass or when paused", () => {
    const now = 1_764_900_000_000;
    const bypassed = buildDnrDynamicRules({
      focusShieldActive: true,
      monitoringPaused: false,
      bypassUntilMs: now + 60_000,
      nowMs: now
    });
    assert.equal(bypassed.length, 0);

    const paused = buildDnrDynamicRules({
      focusShieldActive: true,
      monitoringPaused: true,
      nowMs: now
    });
    assert.equal(paused.length, 0);
  });

  it("caps segment flush delta across sleep/hibernate jumps", () => {
    assert.equal(capSegmentElapsedSeconds(1000, 4000), 0); // < 5s ignored
    assert.equal(capSegmentElapsedSeconds(0, 60_000), 60);
    assert.equal(capSegmentElapsedSeconds(0, 3_600_000), 300); // capped at 5 min
  });

  it("builds valid Firestore REST payloads matching firestore.rules v2", () => {
    const dev = buildDeviceRegistrationDoc({
      userId: "u_1",
      deviceId: "browser_abc",
      platform: "BROWSER",
      deviceName: "Laptop Chrome",
      monitoringEnabled: true,
      shieldEnabled: false
    });
    assert.equal(dev.fields.platform.stringValue, "BROWSER");
    assert.equal(dev.fields.deviceSchemaVersion.integerValue, "2");
    assert.equal(dev.fields.revokedAt.integerValue, "0");

    const evt = buildFirestoreActivityEventDoc({
      userId: "u_1",
      deviceId: "win_abc",
      platform: "WINDOWS",
      applicationIdentifier: "obsidian.exe",
      domain: "",
      activityCategory: "STUDY",
      dateKey: "2026-12-05",
      startedAt: 1000,
      endedAt: 61000,
      durationSeconds: 60,
      eventSource: "WINDOWS_AGENT"
    });
    assert.equal(evt.fields.eventSource.stringValue, "WINDOWS_AGENT");
    assert.equal(evt.fields.durationSeconds.integerValue, "60");
  });

  it("acknowledges Windows native bridge events ONLY after HTTP commit succeeds", async () => {
    const sentMessages = [];
    const mockSendNative = async (msg) => {
      sentMessages.push(msg);
      if (msg.type === "PING") {
        return { ok: true, type: "PONG", agentVersion: "1.1.0", deviceId: "win_1", queueDepth: 2 };
      }
      if (msg.type === "FETCH_PENDING") {
        return {
          ok: true,
          type: "PENDING_BATCH",
          device: { deviceId: "win_1", deviceName: "My PC" },
          events: [
            { eventId: "e1", deviceId: "win_1", applicationIdentifier: "obsidian.exe", activityCategory: "STUDY", dateKey: "2026-12-05", startedAt: 1000, endedAt: 61000, durationSeconds: 60 },
            { eventId: "e2", deviceId: "win_1", applicationIdentifier: "steam.exe", activityCategory: "BLOCKED", dateKey: "2026-12-05", startedAt: 62000, endedAt: 122000, durationSeconds: 60 }
          ]
        };
      }
      if (msg.type === "ACK_EVENTS") {
        return { ok: true, ackedCount: msg.eventIds.length };
      }
      return { ok: true };
    };

    // Simulate e1 succeeding in Firestore and e2 failing network commit
    const uploadEvent = async (ev) => ev.eventId === "e1";
    const res = await syncWindowsNativeBridge({
      sendNative: mockSendNative,
      uploadEvent,
      uploadWindowsDevice: async () => true,
      policyPayload: { focusShieldActive: true, monitoringPaused: false, rules: {} }
    });

    assert.equal(res.connected, true);
    assert.equal(res.uploaded, 1);
    assert.equal(res.acked, 1);
    const ackMsg = sentMessages.find((m) => m.type === "ACK_EVENTS");
    assert.deepEqual(ackMsg.eventIds, ["e1"]);
  });
});
