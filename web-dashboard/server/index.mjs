import http from "node:http";
import https from "node:https";
import fs from "node:fs";
import crypto from "node:crypto";
import { pathToFileURL } from "node:url";
import { createVideoRelay } from "./videoRelay.mjs";

const MAX_BODY_BYTES = 64 * 1024;
const SESSION_TTL_MS = 60 * 60 * 1000;
const MAX_FAILED_LOGINS = 5;
const LOCKOUT_MS = 60 * 1000;
const DEFAULT_ALLOWED_ORIGINS = new Set([
  "http://localhost:5173",
  "http://127.0.0.1:5173",
  "http://localhost:4173",
  "http://127.0.0.1:4173"
]);

function hashPasscode(passcode, saltHex = crypto.randomBytes(16).toString("hex")) {
  const derived = crypto.scryptSync(passcode, saltHex, 64).toString("hex");
  return `${saltHex}:${derived}`;
}

function verifyPasscode(passcode, storedHash) {
  if (!storedHash || typeof passcode !== "string") return false;
  const parts = storedHash.split(":");
  if (parts.length !== 2) return false;
  const [saltHex, expectedHex] = parts;
  const actualBuf = crypto.scryptSync(passcode, saltHex, 64);
  const expectedBuf = Buffer.from(expectedHex, "hex");
  if (actualBuf.length !== expectedBuf.length) return false;
  return crypto.timingSafeEqual(actualBuf, expectedBuf);
}

function applySecurityHeaders(req, res, allowedOrigins) {
  res.setHeader("X-Content-Type-Options", "nosniff");
  res.setHeader("X-Frame-Options", "DENY");
  res.setHeader("Referrer-Policy", "no-referrer");
  res.setHeader("Cache-Control", "no-store");
  res.setHeader("Content-Security-Policy", "default-src 'self'; frame-ancestors 'none'");

  const origin = req.headers.origin;
  if (origin && allowedOrigins.has(origin)) {
    res.setHeader("Access-Control-Allow-Origin", origin);
    res.setHeader("Vary", "Origin");
    res.setHeader("Access-Control-Allow-Headers", "Content-Type, Authorization");
    res.setHeader("Access-Control-Allow-Methods", "GET, POST, PATCH, DELETE, OPTIONS");
  }
}

function sendJson(res, status, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(status, {
    "Content-Type": "application/json; charset=utf-8",
    "Content-Length": Buffer.byteLength(body)
  });
  res.end(body);
}

async function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let total = 0;
    const chunks = [];
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > MAX_BODY_BYTES) {
        reject(Object.assign(new Error("Payload too large"), { statusCode: 413 }));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      if (chunks.length === 0) return resolve({});
      try {
        const parsed = JSON.parse(Buffer.concat(chunks).toString("utf8"));
        if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
          return reject(Object.assign(new Error("JSON body must be an object"), { statusCode: 400 }));
        }
        resolve(parsed);
      } catch {
        reject(Object.assign(new Error("Invalid JSON body"), { statusCode: 400 }));
      }
    });
    req.on("error", reject);
  });
}

function sanitizeText(val, maxLen = 80) {
  if (typeof val !== "string") return "";
  return val.trim().slice(0, maxLen);
}

export function createDashboardServer(options = {}) {
  const envPasscode = options.adminPasscode ?? process.env.ADMIN_PASSCODE ?? "";
  let adminPasscodeHash = envPasscode.length >= 8 ? hashPasscode(envPasscode) : null;
  const sessionTtlMs = typeof options.sessionTtlMs === "number" && options.sessionTtlMs >= 50
    ? options.sessionTtlMs
    : SESSION_TTL_MS;

  const allowedOrigins = new Set(DEFAULT_ALLOWED_ORIGINS);
  if (process.env.ALLOWED_ORIGIN) allowedOrigins.add(process.env.ALLOWED_ORIGIN);
  if (Array.isArray(options.allowedOrigins)) {
    for (const o of options.allowedOrigins) allowedOrigins.add(o);
  }

  const sessions = new Map(); // token -> { id, createdAt, expiresAt, role }
  const failedAttempts = new Map(); // clientKey -> { count, lockedUntil }
  const tlsEnabled = Boolean(options.tlsKey && options.tlsCert);
  const videoRelay = createVideoRelay({ allowedOrigins, isTlsEnabled: tlsEnabled });

  const state = {
    devices: [
      {
        id: "dev_living_tv",
        name: "Living Room TV (IR)",
        role: "appliance",
        protocol: "INFRARED",
        compatStatus: "Limited Support",
        online: false,
        paired: false
      },
      {
        id: "dev_win_pc",
        name: "Windows PC Receiver",
        role: "windows_receiver",
        protocol: "WINDOWS_RECEIVER",
        compatStatus: "Limited Support",
        online: false,
        paired: false
      },
      {
        id: "dev_companion",
        name: "Android Companion",
        role: "android_companion",
        protocol: "ANDROID_COMPANION",
        compatStatus: "Limited Support",
        online: false,
        paired: false
      }
    ],
    rooms: [
      { id: "room_living", name: "Living Room", deviceIds: ["dev_living_tv"] },
      { id: "room_office", name: "Office", deviceIds: ["dev_win_pc"] }
    ],
    groups: [
      { id: "grp_living", name: "Living Room", memberIds: ["dev_living_tv"] }
    ],
    automations: [
      { id: "auto_movie", name: "Movie Time", mode: "SEQUENTIAL", enabled: true, actions: ["dev_living_tv:POWER"] }
    ],
    companions: [
      {
        id: "comp_win_1",
        name: "Windows PC Receiver",
        role: "windows_receiver",
        status: "DISCONNECTED",
        scopes: ["media", "volume", "input"]
      }
    ],
    privacy: {
      lowBandwidthMode: false,
      twoStepSensitive: true,
      retentionDays: 30
    },
    history: [
      {
        id: "evt_boot",
        eventType: "SERVER_STARTED",
        actor: "system",
        outcome: "READY",
        detail: "Local management API initialized (public control endpoints disabled).",
        timestampUtc: new Date().toISOString()
      }
    ]
  };

  function logEvent(eventType, actor, outcome, detail) {
    state.history.unshift({
      id: `evt_${crypto.randomUUID().slice(0, 8)}`,
      eventType,
      actor,
      outcome,
      detail,
      timestampUtc: new Date().toISOString()
    });
    if (state.history.length > 200) state.history.length = 200;
  }

  function extractBearer(req) {
    const auth = req.headers.authorization;
    if (!auth || !auth.startsWith("Bearer ")) return null;
    return auth.slice("Bearer ".length).trim();
  }

  function pruneExpiredSessions() {
    const now = Date.now();
    for (const [token, session] of sessions.entries()) {
      if (now > session.expiresAt) sessions.delete(token);
    }
  }

  function requireAuth(req, res) {
    const token = extractBearer(req);
    if (!token) {
      sendJson(res, 401, { error: "Authentication required." });
      return null;
    }
    const session = sessions.get(token);
    if (!session || Date.now() > session.expiresAt) {
      sessions.delete(token);
      sendJson(res, 401, { error: "Session expired or invalid." });
      return null;
    }
    return { token, session };
  }

  function issueSession() {
    const token = crypto.randomBytes(32).toString("base64url");
    const now = Date.now();
    const record = {
      id: `ses_${crypto.randomUUID().slice(0, 8)}`,
      createdAt: now,
      expiresAt: now + sessionTtlMs,
      role: "owner"
    };
    sessions.set(token, record);
    return {
      token,
      sessionId: record.id,
      expiresAt: new Date(record.expiresAt).toISOString(),
      role: record.role
    };
  }

  function checkRateLimit(clientKey) {
    const info = failedAttempts.get(clientKey);
    if (!info) return { allowed: true };
    if (info.lockedUntil && Date.now() < info.lockedUntil) {
      return { allowed: false, retryAfterSec: Math.ceil((info.lockedUntil - Date.now()) / 1000) };
    }
    if (info.lockedUntil && Date.now() >= info.lockedUntil) {
      failedAttempts.delete(clientKey);
    }
    return { allowed: true };
  }

  function recordFailure(clientKey) {
    const info = failedAttempts.get(clientKey) ?? { count: 0, lockedUntil: 0 };
    info.count += 1;
    if (info.count >= MAX_FAILED_LOGINS) {
      info.lockedUntil = Date.now() + LOCKOUT_MS;
      logEvent("AUTH_LOCKOUT", clientKey, "LOCKED", `Locked out after ${info.count} failed login attempts.`);
    }
    failedAttempts.set(clientKey, info);
  }

  const handler = async (req, res) => {
    applySecurityHeaders(req, res, allowedOrigins);

    if (req.method === "OPTIONS") {
      res.writeHead(204);
      res.end();
      return;
    }

    const url = new URL(req.url ?? "/", "http://127.0.0.1");
    const path = url.pathname;
    const method = req.method ?? "GET";
    const clientKey = req.socket.remoteAddress ?? "unknown";

    try {
      // Public auth bootstrap state (never leaks devices or secrets)
      if (method === "GET" && path === "/api/auth/state") {
        return sendJson(res, 200, { requiresSetup: adminPasscodeHash === null });
      }

      // First-run admin setup claim (closed forever once claimed)
      if (method === "POST" && path === "/api/auth/setup") {
        if (adminPasscodeHash !== null) {
          return sendJson(res, 409, { error: "Admin passcode is already configured." });
        }
        const body = await readJsonBody(req);
        const passcode = typeof body.passcode === "string" ? body.passcode : "";
        if (passcode.length < 8) {
          return sendJson(res, 400, { error: "Admin passcode must be at least 8 characters." });
        }
        adminPasscodeHash = hashPasscode(passcode);
        const issued = issueSession();
        logEvent("ADMIN_CLAIMED", "owner", "SUCCESS", "First-run admin passcode configured via scrypt.");
        return sendJson(res, 201, issued);
      }

      if (method === "POST" && path === "/api/auth/login") {
        if (adminPasscodeHash === null) {
          return sendJson(res, 409, { error: "First-run setup required before login." });
        }
        const gate = checkRateLimit(clientKey);
        if (!gate.allowed) {
          res.setHeader("Retry-After", String(gate.retryAfterSec));
          return sendJson(res, 429, { error: "Too many failed attempts. Try again later." });
        }
        const body = await readJsonBody(req);
        const passcode = typeof body.passcode === "string" ? body.passcode : "";
        if (!verifyPasscode(passcode, adminPasscodeHash)) {
          recordFailure(clientKey);
          logEvent("LOGIN_FAILED", clientKey, "DENIED", "Invalid admin passcode.");
          return sendJson(res, 401, { error: "Invalid passcode." });
        }
        failedAttempts.delete(clientKey);
        const issued = issueSession();
        logEvent("LOGIN_SUCCESS", "owner", "AUTHORIZED", "Scoped dashboard session issued.");
        return sendJson(res, 200, issued);
      }

      // Everything below requires valid Bearer authentication
      const auth = requireAuth(req, res);
      if (!auth) return;

      if (method === "POST" && path === "/api/auth/logout") {
        sessions.delete(auth.token);
        logEvent("LOGOUT", "owner", "SUCCESS", "Dashboard session closed.");
        return sendJson(res, 200, { ok: true });
      }

      if (method === "GET" && path === "/api/status") {
        pruneExpiredSessions();
        return sendJson(res, 200, {
          protocolVersion: "1.0.0",
          firestoreCloudSync: false,
          androidCloudSyncProvisioned: true,
          note: "Android Main App uses provisioned Firestore (ai-studio-android-52e375e9-a832-44e8-9d36-43dcb0675cff); Web Dashboard API remains local-only until optional Firebase Web SDK setup.",
          counts: {
            devices: state.devices.length,
            rooms: state.rooms.length,
            groups: state.groups.length,
            automations: state.automations.length,
            activeDashboardSessions: sessions.size
          }
        });
      }

      if (method === "GET" && path === "/api/devices") {
        return sendJson(res, 200, { devices: state.devices });
      }

      if (method === "POST" && path === "/api/devices") {
        const body = await readJsonBody(req);
        const name = sanitizeText(body.name, 60);
        const protocol = sanitizeText(body.protocol, 32) || "WIFI_MDNS";
        const role = ["main", "windows_receiver", "android_companion", "appliance"].includes(body.role)
          ? body.role
          : "appliance";
        if (!name) return sendJson(res, 400, { error: "Device name is required." });

        const device = {
          id: `dev_${crypto.randomUUID().slice(0, 8)}`,
          name,
          role,
          protocol,
          compatStatus: "Unverified",
          online: false,
          paired: false
        };
        state.devices.push(device);
        logEvent("DEVICE_ADDED", "owner", "UNVERIFIED", `Added ${name} (${protocol}).`);
        return sendJson(res, 201, { device });
      }

      if (method === "DELETE" && path.startsWith("/api/devices/")) {
        const id = decodeURIComponent(path.slice("/api/devices/".length));
        const idx = state.devices.findIndex((d) => d.id === id);
        if (idx === -1) return sendJson(res, 404, { error: "Device not found." });
        const [removed] = state.devices.splice(idx, 1);
        state.rooms.forEach((r) => {
          r.deviceIds = r.deviceIds.filter((x) => x !== id);
        });
        state.groups.forEach((g) => {
          g.memberIds = g.memberIds.filter((x) => x !== id);
        });
        logEvent("DEVICE_REMOVED", "owner", "SUCCESS", `Removed ${removed.name}.`);
        return sendJson(res, 200, { removedId: id });
      }

      if (method === "GET" && path === "/api/rooms") {
        return sendJson(res, 200, { rooms: state.rooms });
      }

      if (method === "POST" && path === "/api/rooms") {
        const body = await readJsonBody(req);
        const name = sanitizeText(body.name, 50);
        const validIds = new Set(state.devices.map((d) => d.id));
        const deviceIds = Array.isArray(body.deviceIds)
          ? body.deviceIds.filter((x) => typeof x === "string" && validIds.has(x)).slice(0, 32)
          : [];
        if (!name) return sendJson(res, 400, { error: "Room name is required." });
        const room = { id: `room_${crypto.randomUUID().slice(0, 8)}`, name, deviceIds };
        state.rooms.push(room);
        logEvent("ROOM_CREATED", "owner", "SUCCESS", `Created room '${name}'.`);
        return sendJson(res, 201, { room });
      }

      if (method === "DELETE" && path.startsWith("/api/rooms/")) {
        const id = decodeURIComponent(path.slice("/api/rooms/".length));
        const idx = state.rooms.findIndex((r) => r.id === id);
        if (idx === -1) return sendJson(res, 404, { error: "Room not found." });
        state.rooms.splice(idx, 1);
        logEvent("ROOM_REMOVED", "owner", "SUCCESS", `Deleted room ${id}.`);
        return sendJson(res, 200, { removedId: id });
      }

      if (method === "GET" && path === "/api/groups") {
        return sendJson(res, 200, { groups: state.groups });
      }

      if (method === "POST" && path === "/api/groups") {
        const body = await readJsonBody(req);
        const name = sanitizeText(body.name, 50);
        const memberIds = Array.isArray(body.memberIds)
          ? body.memberIds.filter((x) => typeof x === "string").slice(0, 32)
          : [];
        if (!name) return sendJson(res, 400, { error: "Group name is required." });
        const group = { id: `grp_${crypto.randomUUID().slice(0, 8)}`, name, memberIds };
        state.groups.push(group);
        logEvent("GROUP_CREATED", "owner", "SUCCESS", `Created group '${name}'.`);
        return sendJson(res, 201, { group });
      }

      if (method === "DELETE" && path.startsWith("/api/groups/")) {
        const id = decodeURIComponent(path.slice("/api/groups/".length));
        const idx = state.groups.findIndex((g) => g.id === id);
        if (idx === -1) return sendJson(res, 404, { error: "Group not found." });
        state.groups.splice(idx, 1);
        logEvent("GROUP_REMOVED", "owner", "SUCCESS", `Deleted group ${id}.`);
        return sendJson(res, 200, { removedId: id });
      }

      if (method === "GET" && path === "/api/automations") {
        return sendJson(res, 200, { automations: state.automations });
      }

      if (method === "POST" && path === "/api/automations") {
        const body = await readJsonBody(req);
        const name = sanitizeText(body.name, 60);
        const mode = body.mode === "PARALLEL" ? "PARALLEL" : "SEQUENTIAL";
        const actions = Array.isArray(body.actions)
          ? body.actions.filter((x) => typeof x === "string").map((x) => x.slice(0, 80)).slice(0, 20)
          : [];
        if (!name) return sendJson(res, 400, { error: "Automation name is required." });
        const automation = {
          id: `auto_${crypto.randomUUID().slice(0, 8)}`,
          name,
          mode,
          enabled: true,
          actions
        };
        state.automations.push(automation);
        logEvent("AUTOMATION_CREATED", "owner", "SUCCESS", `Created automation '${name}'.`);
        return sendJson(res, 201, { automation });
      }

      if (method === "PATCH" && path.startsWith("/api/automations/")) {
        const id = decodeURIComponent(path.slice("/api/automations/".length));
        const auto = state.automations.find((a) => a.id === id);
        if (!auto) return sendJson(res, 404, { error: "Automation not found." });
        const body = await readJsonBody(req);
        if (typeof body.enabled === "boolean") auto.enabled = body.enabled;
        logEvent("AUTOMATION_UPDATED", "owner", "SUCCESS", `${auto.name} enabled=${auto.enabled}.`);
        return sendJson(res, 200, { automation: auto });
      }

      if (method === "DELETE" && path.startsWith("/api/automations/")) {
        const id = decodeURIComponent(path.slice("/api/automations/".length));
        const idx = state.automations.findIndex((a) => a.id === id);
        if (idx === -1) return sendJson(res, 404, { error: "Automation not found." });
        state.automations.splice(idx, 1);
        logEvent("AUTOMATION_REMOVED", "owner", "SUCCESS", `Deleted automation ${id}.`);
        return sendJson(res, 200, { removedId: id });
      }

      if (method === "GET" && path === "/api/history") {
        return sendJson(res, 200, { history: state.history });
      }

      if (method === "GET" && path === "/api/companions") {
        return sendJson(res, 200, { companions: state.companions });
      }

      // Phase 04.1: Authenticated video streaming relay controls (never creates fake streams)
      if (method === "GET" && path === "/api/video/status") {
        return sendJson(res, 200, videoRelay.getStatus());
      }

      if (method === "POST" && path === "/api/video/sessions") {
        const body = await readJsonBody(req);
        const durationMinutes = typeof body.durationMinutes === "number" ? body.durationMinutes : 30;
        const created = videoRelay.createSession({ durationMinutes, scopes: ["screen_share"] });
        logEvent("VIDEO_SESSION_CREATED", "owner", "AUTHORIZED", `Created encrypted AVSR v1 video session ${created.sessionId}.`);
        return sendJson(res, 201, created);
      }

      if (method === "DELETE" && path.startsWith("/api/video/sessions/")) {
        const id = decodeURIComponent(path.slice("/api/video/sessions/".length));
        const revoked = videoRelay.revokeSession(id);
        if (!revoked) return sendJson(res, 404, { error: "Video session not found." });
        logEvent("VIDEO_SESSION_REVOKED", "owner", "REVOKED", `Revoked video session ${id}.`);
        return sendJson(res, 200, { revokedId: id });
      }

      if (method === "POST" && path.startsWith("/api/companions/") && path.endsWith("/revoke")) {
        const id = decodeURIComponent(path.slice("/api/companions/".length, -"/revoke".length));
        const comp = state.companions.find((c) => c.id === id);
        if (!comp) return sendJson(res, 404, { error: "Companion not found." });
        comp.status = "REVOKED";
        logEvent("COMPANION_REVOKED", "owner", "REVOKED", `Revoked companion ${comp.name}.`);
        return sendJson(res, 200, { companion: comp });
      }

      if (method === "GET" && path === "/api/sessions") {
        pruneExpiredSessions();
        const list = [];
        for (const [tok, s] of sessions.entries()) {
          list.push({
            id: s.id,
            role: s.role,
            createdAtUtc: new Date(s.createdAt).toISOString(),
            expiresAtUtc: new Date(s.expiresAt).toISOString(),
            isCurrent: tok === auth.token
          });
        }
        return sendJson(res, 200, { sessions: list });
      }

      if (method === "DELETE" && path.startsWith("/api/sessions/")) {
        const targetId = decodeURIComponent(path.slice("/api/sessions/".length));
        let foundToken = null;
        for (const [tok, s] of sessions.entries()) {
          if (s.id === targetId) {
            foundToken = tok;
            break;
          }
        }
        if (!foundToken) return sendJson(res, 404, { error: "Session not found." });
        sessions.delete(foundToken);
        logEvent("SESSION_REVOKED", "owner", "REVOKED", `Revoked dashboard session ${targetId}.`);
        return sendJson(res, 200, { revokedId: targetId });
      }

      if (method === "GET" && path === "/api/privacy") {
        return sendJson(res, 200, { privacy: state.privacy });
      }

      if (method === "PATCH" && path === "/api/privacy") {
        const body = await readJsonBody(req);
        if (typeof body.lowBandwidthMode === "boolean") {
          state.privacy.lowBandwidthMode = body.lowBandwidthMode;
        }
        if (typeof body.twoStepSensitive === "boolean") {
          state.privacy.twoStepSensitive = body.twoStepSensitive;
        }
        if (typeof body.retentionDays === "number" && Number.isFinite(body.retentionDays)) {
          const clamped = Math.round(Math.min(365, Math.max(1, body.retentionDays)));
          state.privacy.retentionDays = clamped;
        }
        logEvent(
          "PRIVACY_UPDATED",
          "owner",
          "SUCCESS",
          `lowBandwidth=${state.privacy.lowBandwidthMode}, twoStep=${state.privacy.twoStepSensitive}, retention=${state.privacy.retentionDays}d.`
        );
        return sendJson(res, 200, { privacy: state.privacy });
      }

      if (method === "POST" && path === "/api/security/disconnect-all") {
        const revokedTokens = sessions.size;
        sessions.clear();
        state.devices.forEach((d) => {
          d.online = false;
          d.paired = false;
        });
        state.companions.forEach((c) => {
          c.status = "DISCONNECTED";
        });
        logEvent("DISCONNECT_ALL", "owner", "REVOKED", `Revoked ${revokedTokens} active dashboard session(s) and all companions.`);
        return sendJson(res, 200, { ok: true, revokedSessions: revokedTokens });
      }

      if (method === "GET" && path === "/api/backup/export") {
        logEvent("BACKUP_EXPORTED", "owner", "SUCCESS", "Exported dashboard configuration snapshot.");
        return sendJson(res, 200, {
          exportedAtUtc: new Date().toISOString(),
          version: "1.0.0",
          encryptionNote: "Dashboard JSON snapshot; encrypt with AES-256-GCM passphrase in the Android app before cloud storage.",
          devices: state.devices,
          rooms: state.rooms,
          groups: state.groups,
          automations: state.automations,
          privacy: state.privacy
        });
      }

      if (method === "POST" && path === "/api/backup/restore") {
        const body = await readJsonBody(req);
        if (!body || typeof body !== "object" || body.version !== "1.0.0") {
          return sendJson(res, 400, { error: "Unsupported or missing snapshot version (expected '1.0.0')." });
        }
        if (!Array.isArray(body.devices) || body.devices.length > 100) {
          return sendJson(res, 400, { error: "Snapshot devices must be an array of up to 100 items." });
        }
        const allowedRoles = new Set(["main", "windows_receiver", "android_companion", "appliance"]);
        const restoredDevices = [];
        const seenDeviceIds = new Set();
        for (const raw of body.devices) {
          if (!raw || typeof raw !== "object") continue;
          const id = sanitizeText(raw.id, 48) || `dev_${crypto.randomUUID().slice(0, 8)}`;
          const name = sanitizeText(raw.name, 60);
          if (!name || seenDeviceIds.has(id)) continue;
          seenDeviceIds.add(id);
          restoredDevices.push({
            id,
            name,
            role: allowedRoles.has(raw.role) ? raw.role : "appliance",
            protocol: sanitizeText(raw.protocol, 32) || "WIFI_MDNS",
            // Restored entries never inherit trust, pairing, online state, or secrets
            compatStatus: "Unverified",
            online: false,
            paired: false
          });
        }
        const restoredRooms = Array.isArray(body.rooms)
          ? body.rooms.slice(0, 50).map((raw) => {
              if (!raw || typeof raw !== "object") return null;
              const name = sanitizeText(raw.name, 50);
              if (!name) return null;
              return {
                id: sanitizeText(raw.id, 48) || `room_${crypto.randomUUID().slice(0, 8)}`,
                name,
                deviceIds: Array.isArray(raw.deviceIds)
                  ? raw.deviceIds.filter((x) => typeof x === "string" && seenDeviceIds.has(x)).slice(0, 32)
                  : []
              };
            }).filter(Boolean)
          : state.rooms;
        const restoredGroups = Array.isArray(body.groups)
          ? body.groups.slice(0, 50).map((raw) => {
              if (!raw || typeof raw !== "object") return null;
              const name = sanitizeText(raw.name, 50);
              if (!name) return null;
              return {
                id: sanitizeText(raw.id, 48) || `grp_${crypto.randomUUID().slice(0, 8)}`,
                name,
                memberIds: Array.isArray(raw.memberIds)
                  ? raw.memberIds.filter((x) => typeof x === "string" && seenDeviceIds.has(x)).slice(0, 32)
                  : []
              };
            }).filter(Boolean)
          : state.groups;
        const restoredAutos = Array.isArray(body.automations)
          ? body.automations.slice(0, 50).map((raw) => {
              if (!raw || typeof raw !== "object") return null;
              const name = sanitizeText(raw.name, 60);
              if (!name) return null;
              return {
                id: sanitizeText(raw.id, 48) || `auto_${crypto.randomUUID().slice(0, 8)}`,
                name,
                mode: raw.mode === "PARALLEL" ? "PARALLEL" : "SEQUENTIAL",
                enabled: Boolean(raw.enabled),
                actions: Array.isArray(raw.actions)
                  ? raw.actions.filter((x) => typeof x === "string").map((x) => x.slice(0, 80)).slice(0, 20)
                  : []
              };
            }).filter(Boolean)
          : state.automations;

        state.devices = restoredDevices;
        state.rooms = restoredRooms;
        state.groups = restoredGroups;
        state.automations = restoredAutos;
        logEvent(
          "BACKUP_RESTORED",
          "owner",
          "UNVERIFIED",
          `Restored ${restoredDevices.length} device(s), ${restoredRooms.length} room(s), ${restoredGroups.length} group(s), ${restoredAutos.length} automation(s); pairing reset.`
        );
        return sendJson(res, 200, {
          ok: true,
          counts: {
            devices: restoredDevices.length,
            rooms: restoredRooms.length,
            groups: restoredGroups.length,
            automations: restoredAutos.length
          }
        });
      }

      return sendJson(res, 404, { error: "Route not found." });
    } catch (err) {
      const code = err?.statusCode ?? 500;
      return sendJson(res, code, { error: code >= 500 ? "Internal server error." : err.message });
    }
  };

  const server = tlsEnabled
    ? https.createServer({ key: options.tlsKey, cert: options.tlsCert }, handler)
    : http.createServer(handler);
  videoRelay.attachToServer(server);
  server.videoRelay = videoRelay;

  return server;
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const port = Number(process.env.PORT ?? 8787);
  const host = process.env.BIND_HOST ?? "127.0.0.1";
  const certPath = process.env.TLS_CERT_PATH;
  const keyPath = process.env.TLS_KEY_PATH;
  const tlsOpts = certPath && keyPath
    ? { tlsCert: fs.readFileSync(certPath), tlsKey: fs.readFileSync(keyPath) }
    : {};
  const server = createDashboardServer(tlsOpts);
  const proto = tlsOpts.tlsCert ? "https" : "http";
  server.listen(port, host, () => {
    console.log(`ALL IN ONE REMOTE Web API listening on ${proto}://${host}:${port} (local-only bind, /v1/video enabled)`);
  });
}
