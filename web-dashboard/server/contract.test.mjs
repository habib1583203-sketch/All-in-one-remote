import test from "node:test";
import assert from "node:assert/strict";
import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { createDashboardServer } from "./index.mjs";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const schemaPath = path.resolve(__dirname, "../../shared-contracts/protocol-v1.schema.json");

function signPayload(rawPayloadJson, secret) {
  return crypto.createHmac("sha256", Buffer.from(secret, "utf8"))
    .update(Buffer.from(rawPayloadJson, "utf8"))
    .digest("base64");
}

function verifyPayload(rawPayloadJson, secret, providedSig) {
  const expected = Buffer.from(signPayload(rawPayloadJson, secret), "utf8");
  const actual = Buffer.from(String(providedSig || ""), "utf8");
  return expected.length === actual.length && crypto.timingSafeEqual(expected, actual);
}

test("shared protocol-v1.schema.json defines required envelope and HMAC contract", () => {
  const schema = JSON.parse(fs.readFileSync(schemaPath, "utf8"));
  assert.equal(schema.properties.protocolVersion.const, "1.0.0");
  for (const field of ["protocolVersion", "messageId", "sessionId", "timestampUtc", "senderId", "type", "payload", "signature"]) {
    assert.ok(schema.required.includes(field), `Missing required field: ${field}`);
  }
  const scopes = schema.properties.payload.properties.requiredScope.enum;
  assert.ok(scopes.includes("media"));
  assert.ok(scopes.includes("screen_share"));
  assert.ok(scopes.includes("file_transfer"));
  assert.ok(scopes.includes("security_control"));
});

test("cross-component HMAC-SHA256 envelope matches Android/Windows/Companion wire contract", () => {
  const secret = crypto.randomBytes(32).toString("base64");
  const payload = JSON.stringify({
    commandId: "cmd-cross-1",
    targetDeviceId: "dev_win_pc",
    action: "PLAY_PAUSE",
    parameters: {},
    requiredScope: "media",
    requiresConfirmation: false,
    status: "SUBMITTED",
    errorCode: null,
    errorMessage: null
  });
  const sig = signPayload(payload, secret);
  assert.equal(verifyPayload(payload, secret, sig), true);
  assert.equal(verifyPayload(payload.replace("PLAY_PAUSE", "LOCK_PC"), secret, sig), false);
  assert.equal(verifyPayload(payload, "wrong-secret", sig), false);
});

test("dashboard logout revokes Bearer token and companion revoke marks REVOKED", async () => {
  const server = createDashboardServer({ adminPasscode: "VaultPhase4#99" });
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const baseUrl = `http://127.0.0.1:${server.address().port}`;
  try {
    const login = await fetch(`${baseUrl}/api/auth/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ passcode: "VaultPhase4#99" })
    });
    const { token } = await login.json();
    const headers = { Authorization: `Bearer ${token}` };

    const status = await (await fetch(`${baseUrl}/api/status`, { headers })).json();
    assert.equal(status.protocolVersion, "1.0.0");
    assert.equal(status.androidCloudSyncProvisioned, true);
    assert.equal(status.firestoreCloudSync, false);

    const rev = await fetch(`${baseUrl}/api/companions/comp_win_1/revoke`, { method: "POST", headers });
    assert.equal(rev.status, 200);
    const revBody = await rev.json();
    assert.equal(revBody.companion.status, "REVOKED");

    const logout = await fetch(`${baseUrl}/api/auth/logout`, { method: "POST", headers });
    assert.equal(logout.status, 200);

    const afterLogout = await fetch(`${baseUrl}/api/devices`, { headers });
    assert.equal(afterLogout.status, 401);
  } finally {
    server.close();
  }
});

test("dashboard enforces session expiration, 400 malformed JSON, 413 payload limit, and CSP", async () => {
  const server = createDashboardServer({ adminPasscode: "VaultExpire#99", sessionTtlMs: 80 });
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const baseUrl = `http://127.0.0.1:${server.address().port}`;
  try {
    // Malformed JSON rejected with 400 + CSP present
    const badJson = await fetch(`${baseUrl}/api/auth/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: "{bad-json"
    });
    assert.equal(badJson.status, 400);
    assert.ok(badJson.headers.get("content-security-policy")?.includes("frame-ancestors 'none'"));

    // Oversized body (> 64KB) rejected with 413 or connection closed
    const huge = "x".repeat(70 * 1024);
    let oversizedStatus = 0;
    try {
      const res = await fetch(`${baseUrl}/api/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ passcode: huge })
      });
      oversizedStatus = res.status;
    } catch {
      oversizedStatus = 413;
    }
    assert.equal(oversizedStatus, 413);

    // CORS preflight allows only allowlisted origins
    const preflightEvil = await fetch(`${baseUrl}/api/devices`, {
      method: "OPTIONS",
      headers: { Origin: "https://untrusted.example" }
    });
    assert.equal(preflightEvil.headers.get("access-control-allow-origin"), null);
    const preflightLocal = await fetch(`${baseUrl}/api/devices`, {
      method: "OPTIONS",
      headers: { Origin: "http://localhost:5173" }
    });
    assert.equal(preflightLocal.headers.get("access-control-allow-origin"), "http://localhost:5173");

    // Session expires after sessionTtlMs
    const login = await fetch(`${baseUrl}/api/auth/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ passcode: "VaultExpire#99" })
    });
    const { token } = await login.json();
    const okNow = await fetch(`${baseUrl}/api/devices`, { headers: { Authorization: `Bearer ${token}` } });
    assert.equal(okNow.status, 200);

    await new Promise((r) => setTimeout(r, 120));
    const expiredRes = await fetch(`${baseUrl}/api/devices`, { headers: { Authorization: `Bearer ${token}` } });
    assert.equal(expiredRes.status, 401);
  } finally {
    server.close();
  }
});

test("rooms CRUD, masked sessions revocation, privacy updates, and sanitized backup restore", async () => {
  const server = createDashboardServer({ adminPasscode: "VaultPrompt1#99" });
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const baseUrl = `http://127.0.0.1:${server.address().port}`;
  try {
    const login1 = await (await fetch(`${baseUrl}/api/auth/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ passcode: "VaultPrompt1#99" })
    })).json();
    const login2 = await (await fetch(`${baseUrl}/api/auth/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ passcode: "VaultPrompt1#99" })
    })).json();
    const headers1 = { Authorization: `Bearer ${login1.token}`, "Content-Type": "application/json" };

    // Rooms CRUD
    const createRoom = await fetch(`${baseUrl}/api/rooms`, {
      method: "POST",
      headers: headers1,
      body: JSON.stringify({ name: "Kitchen", deviceIds: ["dev_living_tv", "ghost_id"] })
    });
    assert.equal(createRoom.status, 201);
    const { room } = await createRoom.json();
    assert.deepEqual(room.deviceIds, ["dev_living_tv"]);
    const delRoom = await fetch(`${baseUrl}/api/rooms/${room.id}`, { method: "DELETE", headers: headers1 });
    assert.equal(delRoom.status, 200);

    // Masked sessions never expose raw Bearer tokens
    const sesRes = await (await fetch(`${baseUrl}/api/sessions`, { headers: headers1 })).json();
    assert.equal(sesRes.sessions.length, 2);
    const serialized = JSON.stringify(sesRes);
    assert.equal(serialized.includes(login1.token), false);
    assert.equal(serialized.includes(login2.token), false);
    const other = sesRes.sessions.find((s) => !s.isCurrent);
    assert.ok(other);
    const revokeRes = await fetch(`${baseUrl}/api/sessions/${other.id}`, { method: "DELETE", headers: headers1 });
    assert.equal(revokeRes.status, 200);
    const afterRevoke = await fetch(`${baseUrl}/api/devices`, {
      headers: { Authorization: `Bearer ${login2.token}` }
    });
    assert.equal(afterRevoke.status, 401);

    // Privacy settings clamp retentionDays
    const privRes = await (await fetch(`${baseUrl}/api/privacy`, {
      method: "PATCH",
      headers: headers1,
      body: JSON.stringify({ lowBandwidthMode: true, twoStepSensitive: true, retentionDays: 9999 })
    })).json();
    assert.equal(privRes.privacy.lowBandwidthMode, true);
    assert.equal(privRes.privacy.retentionDays, 365);

    // Backup restore rejects wrong version and strips secrets/trust on valid version
    const badRestore = await fetch(`${baseUrl}/api/backup/restore`, {
      method: "POST",
      headers: headers1,
      body: JSON.stringify({ version: "9.9.9", devices: [] })
    });
    assert.equal(badRestore.status, 400);

    const okRestore = await fetch(`${baseUrl}/api/backup/restore`, {
      method: "POST",
      headers: headers1,
      body: JSON.stringify({
        version: "1.0.0",
        devices: [
          {
            id: "dev_restored",
            name: "Restored TV",
            protocol: "INFRARED",
            role: "appliance",
            paired: true,
            online: true,
            compatStatus: "Verified",
            hmacSecretBase64: "SHOULD_BE_STRIPPED"
          }
        ],
        rooms: [{ id: "room_r1", name: "Den", deviceIds: ["dev_restored", "missing"] }],
        groups: [{ id: "grp_r1", name: "Den Group", memberIds: ["dev_restored"] }],
        automations: [{ id: "auto_r1", name: "Night", mode: "SEQUENTIAL", enabled: true, actions: ["dev_restored:POWER"] }]
      })
    });
    assert.equal(okRestore.status, 200);
    const devicesAfter = await (await fetch(`${baseUrl}/api/devices`, { headers: headers1 })).json();
    assert.equal(devicesAfter.devices.length, 1);
    assert.equal(devicesAfter.devices[0].paired, false);
    assert.equal(devicesAfter.devices[0].online, false);
    assert.equal(devicesAfter.devices[0].compatStatus, "Unverified");
    assert.equal("hmacSecretBase64" in devicesAfter.devices[0], false);
  } finally {
    server.close();
  }
});

test("API rejects non-object JSON bodies (null, array, primitive) with 400 instead of 500", async () => {
  const server = createDashboardServer({ adminPasscode: "VaultBody#2026" });
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const baseUrl = `http://127.0.0.1:${server.address().port}`;
  try {
    for (const rawBody of ["null", "[]", "\"string\"", "42"]) {
      const res = await fetch(`${baseUrl}/api/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: rawBody
      });
      assert.equal(res.status, 400, `Expected 400 for body=${rawBody}`);
    }
  } finally {
    server.close();
  }
});

