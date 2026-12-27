import test from "node:test";
import assert from "node:assert/strict";
import { createDashboardServer } from "./index.mjs";

async function startServer(opts = {}) {
  const server = createDashboardServer(opts);
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const addr = server.address();
  const baseUrl = `http://127.0.0.1:${addr.port}`;
  return { server, baseUrl };
}

test("unauthenticated requests are rejected with 401 and security headers", async () => {
  const { server, baseUrl } = await startServer({ adminPasscode: "StrongAdmin#99" });
  try {
    const res = await fetch(`${baseUrl}/api/devices`);
    assert.equal(res.status, 401);
    assert.equal(res.headers.get("x-content-type-options"), "nosniff");
    assert.equal(res.headers.get("x-frame-options"), "DENY");
    assert.equal(res.headers.get("access-control-allow-origin"), null);
  } finally {
    server.close();
  }
});

test("first-run setup claims admin once and closes permanently", async () => {
  const { server, baseUrl } = await startServer({ adminPasscode: "" });
  try {
    const stateBefore = await (await fetch(`${baseUrl}/api/auth/state`)).json();
    assert.equal(stateBefore.requiresSetup, true);

    const shortRes = await fetch(`${baseUrl}/api/auth/setup`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ passcode: "short" })
    });
    assert.equal(shortRes.status, 400);

    const setupRes = await fetch(`${baseUrl}/api/auth/setup`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ passcode: "OwnerVault#2026" })
    });
    assert.equal(setupRes.status, 201);
    const { token } = await setupRes.json();
    assert.ok(token.length >= 32);

    const secondSetup = await fetch(`${baseUrl}/api/auth/setup`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ passcode: "HijackTry#9999" })
    });
    assert.equal(secondSetup.status, 409);
  } finally {
    server.close();
  }
});

test("login enforces lockout after five wrong passcodes", async () => {
  const { server, baseUrl } = await startServer({ adminPasscode: "VaultSecret#88" });
  try {
    for (let i = 0; i < 5; i++) {
      const r = await fetch(`${baseUrl}/api/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ passcode: "wrong-pass" })
      });
      assert.equal(r.status, 401);
    }
    const locked = await fetch(`${baseUrl}/api/auth/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ passcode: "VaultSecret#88" })
    });
    assert.equal(locked.status, 429);
  } finally {
    server.close();
  }
});

test("authenticated CRUD and disconnect-all revoke active Bearer tokens", async () => {
  const { server, baseUrl } = await startServer({ adminPasscode: "VaultSecret#88" });
  try {
    const loginRes = await fetch(`${baseUrl}/api/auth/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ passcode: "VaultSecret#88" })
    });
    const { token } = await loginRes.json();
    const authHeaders = { Authorization: `Bearer ${token}`, "Content-Type": "application/json" };

    // Add device
    const addRes = await fetch(`${baseUrl}/api/devices`, {
      method: "POST",
      headers: authHeaders,
      body: JSON.stringify({ name: "Office Projector", protocol: "WIFI_MDNS", role: "appliance" })
    });
    assert.equal(addRes.status, 201);
    const { device } = await addRes.json();
    assert.equal(device.compatStatus, "Unverified");

    // Create group
    const grpRes = await fetch(`${baseUrl}/api/groups`, {
      method: "POST",
      headers: authHeaders,
      body: JSON.stringify({ name: "Conference", memberIds: [device.id] })
    });
    assert.equal(grpRes.status, 201);

    // Export snapshot
    const expRes = await fetch(`${baseUrl}/api/backup/export`, { headers: authHeaders });
    assert.equal(expRes.status, 200);
    const snap = await expRes.json();
    assert.ok(snap.devices.some((d) => d.id === device.id));

    // Disconnect-all revokes the active token immediately
    const dcRes = await fetch(`${baseUrl}/api/security/disconnect-all`, {
      method: "POST",
      headers: authHeaders
    });
    assert.equal(dcRes.status, 200);

    const afterDc = await fetch(`${baseUrl}/api/devices`, { headers: authHeaders });
    assert.equal(afterDc.status, 401);
  } finally {
    server.close();
  }
});

test("CORS only reflects allowed origins and never wildcard", async () => {
  const { server, baseUrl } = await startServer({ adminPasscode: "VaultSecret#88" });
  try {
    const evil = await fetch(`${baseUrl}/api/auth/state`, {
      headers: { Origin: "https://evil.example" }
    });
    assert.equal(evil.headers.get("access-control-allow-origin"), null);

    const local = await fetch(`${baseUrl}/api/auth/state`, {
      headers: { Origin: "http://localhost:5173" }
    });
    assert.equal(local.headers.get("access-control-allow-origin"), "http://localhost:5173");
  } finally {
    server.close();
  }
});
