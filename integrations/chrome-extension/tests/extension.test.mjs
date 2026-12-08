import { describe, it } from "node:test";
import assert from "node:assert/strict";
import {
  NATIVE_BRIDGE_HOST,
  NOVA_DATABASE_ID,
  NOVA_PROJECT_ID
} from "../nova_constants.js";
import {
  buildDeviceRegistrationDoc,
  buildDnrDynamicRules,
  buildFirestoreActivityEventDoc,
  buildFocusShieldUiState,
  capSegmentElapsedSeconds,
  classifyDomain,
  extractHostname,
  flushActiveSegmentState,
  getUserDayBucket,
  shouldEnforceFocusShield,
  syncWindowsNativeBridge,
  validateTokenRefreshIdentity
} from "../core_logic.js";

describe("NOVA Chrome Extension Core Logic", () => {
  it("locks canonical Firebase Project ID, Firestore Database ID, and Native Host", () => {
    assert.equal(NOVA_PROJECT_ID, "gen-lang-client-0652941312");
    assert.equal(
      NOVA_DATABASE_ID,
      "ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31"
    );
    assert.equal(NATIVE_BRIDGE_HOST, "com.nova.local_bridge");
  });

  it("extracts clean hostnames only for http/https URLs", () => {
    assert.equal(extractHostname("https://www.khanacademy.org/math"), "khanacademy.org");
    assert.equal(extractHostname("chrome://extensions"), null);
    assert.equal(extractHostname("file:///tmp/test.html"), null);
  });

  it("handles epoch-zero, valid intervals, and malformed/negative numeric timestamps safely", () => {
    assert.equal(capSegmentElapsedSeconds(0, 60_000), 60);
    assert.equal(capSegmentElapsedSeconds(0, 3_600_000), 300); // capped at 5 min
    assert.equal(capSegmentElapsedSeconds(1000, 4000), 0); // < 5s ignored
    assert.equal(capSegmentElapsedSeconds(-10, 60_000), 0); // negative start rejected
    assert.equal(capSegmentElapsedSeconds(NaN, 60_000), 0);
    assert.equal(capSegmentElapsedSeconds(10_000, Infinity), 0);
    assert.equal(capSegmentElapsedSeconds(60_000, 30_000), 0); // now < start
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

  it("separates Focus Shield preference from remote Focus Lease, bypass, and monitoring pause", () => {
    const now = 1_764_900_000_000;

    // 1. Remote lease active + local focusShieldActive = false -> MUST NOT block
    assert.equal(
      shouldEnforceFocusShield({
        focusShieldActive: false,
        monitoringPaused: false,
        bypassUntilMs: 0,
        nowMs: now
      }),
      false
    );
    const leaseOnlyState = buildFocusShieldUiState({
      focusShieldActive: false,
      remoteLeaseActive: true,
      monitoringPaused: false,
      bypassUntilMs: 0,
      nowMs: now
    });
    assert.equal(leaseOnlyState.enforcing, false);
    assert.equal(leaseOnlyState.badgeText, "Standby (Cloud Lease, Shield Off)");

    // 2. focusShieldActive = true + not paused + no bypass -> blocks
    assert.equal(
      shouldEnforceFocusShield({
        focusShieldActive: true,
        monitoringPaused: false,
        bypassUntilMs: 0,
        nowMs: now
      }),
      true
    );
    const armedRules = buildDnrDynamicRules({
      focusShieldActive: true,
      monitoringPaused: false,
      bypassUntilMs: 0,
      nowMs: now
    });
    assert.equal(armedRules.length > 0, true);

    // 3. focusShieldActive = true + active 2-minute bypass -> temporarily unblocked without turning shield OFF
    const bypassState = buildFocusShieldUiState({
      focusShieldActive: true,
      remoteLeaseActive: true,
      monitoringPaused: false,
      bypassUntilMs: now + 60_000,
      nowMs: now
    });
    assert.equal(bypassState.enforcing, false);
    assert.equal(bypassState.bypassActive, true);
    assert.equal(bypassState.badgeText, "2m Bypass");
    const bypassedRules = buildDnrDynamicRules({
      focusShieldActive: true,
      monitoringPaused: false,
      bypassUntilMs: now + 60_000,
      nowMs: now
    });
    assert.equal(bypassedRules.length, 0);

    // 4. Bypass expired -> automatically enforces again because focusShieldActive stayed true
    assert.equal(
      shouldEnforceFocusShield({
        focusShieldActive: true,
        monitoringPaused: false,
        bypassUntilMs: now - 1000,
        nowMs: now
      }),
      true
    );

    // 5. Paused monitoring -> clears DNR blocking rules
    const pausedRules = buildDnrDynamicRules({
      focusShieldActive: true,
      monitoringPaused: true,
      nowMs: now
    });
    assert.equal(pausedRules.length, 0);
  });

  it("isolates domain buckets across Account A -> sign-out -> Account B -> Account A and rejects refresh UID mismatch", () => {
    const dateKey = "2026-12-06";
    let bucketsByUser = {};

    // Account A logs 120s on khanacademy.org
    const flushA = flushActiveSegmentState({
      activeTracking: { userId: "uid_A", domain: "khanacademy.org", startedAtMs: 10_000, windowFocused: true },
      dailyBucketsByUser: bucketsByUser,
      currentUserId: "uid_A",
      nowMs: 130_000,
      dateKey
    });
    bucketsByUser = flushA.nextBucketsByUser;
    assert.equal(getUserDayBucket(bucketsByUser, "uid_A", dateKey)["khanacademy.org"].durationSeconds, 120);
    assert.deepEqual(getUserDayBucket(bucketsByUser, "uid_B", dateKey), {});

    // Even if stale activeTracking from uid_A lingered when signed in as uid_B, flush refuses cross-account attribution
    const crossLeakAttempt = flushActiveSegmentState({
      activeTracking: { userId: "uid_A", domain: "khanacademy.org", startedAtMs: 130_000, windowFocused: true },
      dailyBucketsByUser: bucketsByUser,
      currentUserId: "uid_B",
      nowMs: 250_000,
      dateKey
    });
    assert.equal(crossLeakAttempt.flushedSeconds, 0);
    assert.deepEqual(getUserDayBucket(crossLeakAttempt.nextBucketsByUser, "uid_B", dateKey), {});

    // Account B tracks reddit.com independently
    const flushB = flushActiveSegmentState({
      activeTracking: { userId: "uid_B", domain: "reddit.com", startedAtMs: 300_000, windowFocused: true },
      dailyBucketsByUser: bucketsByUser,
      currentUserId: "uid_B",
      nowMs: 390_000,
      dateKey
    });
    bucketsByUser = flushB.nextBucketsByUser;
    assert.equal(getUserDayBucket(bucketsByUser, "uid_B", dateKey)["reddit.com"].durationSeconds, 90);
    assert.equal(getUserDayBucket(bucketsByUser, "uid_A", dateKey)["khanacademy.org"].durationSeconds, 120);
    assert.equal(getUserDayBucket(bucketsByUser, "uid_A", dateKey)["reddit.com"], undefined);

    // Refresh token user_id mismatch MUST be rejected
    assert.equal(validateTokenRefreshIdentity("uid_A", { id_token: "tok", user_id: "uid_B" }).ok, false);
    assert.equal(validateTokenRefreshIdentity("uid_A", { id_token: "tok", user_id: "uid_A" }).ok, true);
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
      if (msg.type === "SET_ACTIVE_USER") {
        return { ok: true, activeUserId: msg.userId };
      }
      if (msg.type === "PING") {
        return { ok: true, type: "PONG", agentVersion: "1.2.0", deviceId: "win_1", queueDepth: 3 };
      }
      if (msg.type === "FETCH_PENDING") {
        return {
          ok: true,
          type: "PENDING_BATCH",
          device: { deviceId: "win_1", deviceName: "HP EliteBook G6" },
          events: [
            { eventId: "e1", userId: "uid_A", deviceId: "win_1", applicationIdentifier: "obsidian.exe", activityCategory: "STUDY", dateKey: "2026-12-05", startedAt: 1000, endedAt: 61000, durationSeconds: 60 },
            { eventId: "e2", userId: "uid_A", deviceId: "win_1", applicationIdentifier: "steam.exe", activityCategory: "BLOCKED", dateKey: "2026-12-05", startedAt: 62000, endedAt: 122000, durationSeconds: 60 },
            { eventId: "e_foreign", userId: "uid_B", deviceId: "win_1", applicationIdentifier: "discord.exe", activityCategory: "DISTRACTION", dateKey: "2026-12-05", startedAt: 1000, endedAt: 61000, durationSeconds: 60 }
          ]
        };
      }
      if (msg.type === "ACK_EVENTS") {
        return { ok: true, ackedCount: msg.eventIds.length };
      }
      return { ok: true };
    };

    const uploadedIds = [];
    const uploadEvent = async (ev) => {
      uploadedIds.push(ev.eventId);
      return ev.eventId === "e1";
    };
    const res = await syncWindowsNativeBridge({
      sendNative: mockSendNative,
      currentUserId: "uid_A",
      uploadEvent,
      uploadWindowsDevice: async () => true,
      policyPayload: { focusShieldActive: true, monitoringPaused: false, rules: {} }
    });

    assert.equal(res.connected, true);
    assert.equal(res.uploaded, 1);
    assert.equal(res.acked, 1);
    // Foreign account event must NEVER be uploaded or ACKed
    assert.deepEqual(uploadedIds, ["e1", "e2"]);
    const setUidMsg = sentMessages.find((m) => m.type === "SET_ACTIVE_USER");
    assert.equal(setUidMsg.userId, "uid_A");
    const ackMsg = sentMessages.find((m) => m.type === "ACK_EVENTS");
    assert.deepEqual(ackMsg.eventIds, ["e1"]);
    assert.equal(ackMsg.userId, "uid_A");
  });
});
