import React, { useCallback, useEffect, useState } from "react";
import {
  AuditEntry,
  AutomationRule,
  CompanionPeer,
  DashboardStatus,
  DeviceGroup,
  PeerDevice,
  PrivacySettings,
  RoomItem,
  SessionSummary
} from "./types";

type TabKey =
  | "devices"
  | "rooms"
  | "groups"
  | "automations"
  | "companions"
  | "security"
  | "history"
  | "backup"
  | "account";

/**
 * Auth-gated Web Management Dashboard for ALL IN ONE REMOTE.
 * - Bearer token lives exclusively in React memory (never persisted in browser storage).
 * - First-run admin setup claims a scrypt-hashed passcode (>= 8 chars) on the backend API.
 * - Zero hardcoded passwords and zero unauthenticated device-control endpoints.
 */
export default function App() {
  const [requiresSetup, setRequiresSetup] = useState<boolean | null>(null);
  const [token, setToken] = useState<string | null>(null);
  const [passcode, setPasscode] = useState("");
  const [authError, setAuthError] = useState<string | null>(null);
  const [activeTab, setActiveTab] = useState<TabKey>("devices");
  const [banner, setBanner] = useState<string | null>(null);

  const [status, setStatus] = useState<DashboardStatus | null>(null);
  const [devices, setDevices] = useState<PeerDevice[]>([]);
  const [rooms, setRooms] = useState<RoomItem[]>([]);
  const [groups, setGroups] = useState<DeviceGroup[]>([]);
  const [automations, setAutomations] = useState<AutomationRule[]>([]);
  const [companions, setCompanions] = useState<CompanionPeer[]>([]);
  const [sessions, setSessions] = useState<SessionSummary[]>([]);
  const [privacy, setPrivacy] = useState<PrivacySettings>({
    lowBandwidthMode: false,
    twoStepSensitive: true,
    retentionDays: 30
  });
  const [history, setHistory] = useState<AuditEntry[]>([]);
  const [backupJson, setBackupJson] = useState<string>("");
  const [restoreJson, setRestoreJson] = useState<string>("");

  const [newDeviceName, setNewDeviceName] = useState("");
  const [newRoomName, setNewRoomName] = useState("");
  const [newGroupName, setNewGroupName] = useState("");
  const [newAutoName, setNewAutoName] = useState("");

  useEffect(() => {
    fetch("/api/auth/state")
      .then((r) => r.json())
      .then((d) => setRequiresSetup(Boolean(d.requiresSetup)))
      .catch(() => setAuthError("Local API server is offline. Run `npm run start:server`."));
  }, []);

  const authFetch = useCallback(
    async (path: string, init: RequestInit = {}) => {
      if (!token) throw new Error("Not authenticated");
      const headers = new Headers(init.headers);
      headers.set("Authorization", `Bearer ${token}`);
      if (init.body && !headers.has("Content-Type")) {
        headers.set("Content-Type", "application/json");
      }
      const res = await fetch(path, { ...init, headers });
      if (res.status === 401) {
        setToken(null);
        setAuthError("Session expired or revoked.");
        throw new Error("Unauthorized");
      }
      return res;
    },
    [token]
  );

  const refreshAll = useCallback(async () => {
    if (!token) return;
    try {
      const [st, d, r, g, a, c, ses, priv, h] = await Promise.all([
        authFetch("/api/status").then((res) => res.json()),
        authFetch("/api/devices").then((res) => res.json()),
        authFetch("/api/rooms").then((res) => res.json()),
        authFetch("/api/groups").then((res) => res.json()),
        authFetch("/api/automations").then((res) => res.json()),
        authFetch("/api/companions").then((res) => res.json()),
        authFetch("/api/sessions").then((res) => res.json()),
        authFetch("/api/privacy").then((res) => res.json()),
        authFetch("/api/history").then((res) => res.json())
      ]);
      setStatus(st);
      setDevices(d.devices ?? []);
      setRooms(r.rooms ?? []);
      setGroups(g.groups ?? []);
      setAutomations(a.automations ?? []);
      setCompanions(c.companions ?? []);
      setSessions(ses.sessions ?? []);
      if (priv.privacy) setPrivacy(priv.privacy);
      setHistory(h.history ?? []);
    } catch {
      // Handled by authFetch on 401
    }
  }, [token, authFetch]);

  useEffect(() => {
    if (token) refreshAll();
  }, [token, refreshAll]);

  async function handleAuthSubmit(e: React.FormEvent) {
    e.preventDefault();
    setAuthError(null);
    const endpoint = requiresSetup ? "/api/auth/setup" : "/api/auth/login";
    try {
      const res = await fetch(endpoint, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ passcode })
      });
      const data = await res.json();
      if (!res.ok) {
        setAuthError(data.error ?? "Authentication failed.");
        return;
      }
      setPasscode("");
      setRequiresSetup(false);
      setToken(data.token);
    } catch {
      setAuthError("Unable to reach backend API.");
    }
  }

  async function handleAddDevice(e: React.FormEvent) {
    e.preventDefault();
    if (!newDeviceName.trim()) return;
    const res = await authFetch("/api/devices", {
      method: "POST",
      body: JSON.stringify({ name: newDeviceName, protocol: "WIFI_MDNS", role: "appliance" })
    });
    if (res.ok) {
      setNewDeviceName("");
      setBanner("Device added as Unverified. Complete PIN pairing in the Android app.");
      refreshAll();
    }
  }

  async function handleDeleteDevice(id: string) {
    const res = await authFetch(`/api/devices/${encodeURIComponent(id)}`, { method: "DELETE" });
    if (res.ok) refreshAll();
  }

  async function handleAddRoom(e: React.FormEvent) {
    e.preventDefault();
    if (!newRoomName.trim()) return;
    const res = await authFetch("/api/rooms", {
      method: "POST",
      body: JSON.stringify({ name: newRoomName, deviceIds: [] })
    });
    if (res.ok) {
      setNewRoomName("");
      refreshAll();
    }
  }

  async function handleDeleteRoom(id: string) {
    const res = await authFetch(`/api/rooms/${encodeURIComponent(id)}`, { method: "DELETE" });
    if (res.ok) refreshAll();
  }

  async function handleAddGroup(e: React.FormEvent) {
    e.preventDefault();
    if (!newGroupName.trim()) return;
    const res = await authFetch("/api/groups", {
      method: "POST",
      body: JSON.stringify({ name: newGroupName, memberIds: devices.slice(0, 1).map((d) => d.id) })
    });
    if (res.ok) {
      setNewGroupName("");
      refreshAll();
    }
  }

  async function handleDeleteGroup(id: string) {
    const res = await authFetch(`/api/groups/${encodeURIComponent(id)}`, { method: "DELETE" });
    if (res.ok) refreshAll();
  }

  async function handleAddAutomation(e: React.FormEvent) {
    e.preventDefault();
    if (!newAutoName.trim()) return;
    const res = await authFetch("/api/automations", {
      method: "POST",
      body: JSON.stringify({ name: newAutoName, mode: "SEQUENTIAL", actions: [] })
    });
    if (res.ok) {
      setNewAutoName("");
      refreshAll();
    }
  }

  async function handleToggleAutomation(rule: AutomationRule) {
    await authFetch(`/api/automations/${encodeURIComponent(rule.id)}`, {
      method: "PATCH",
      body: JSON.stringify({ enabled: !rule.enabled })
    });
    refreshAll();
  }

  async function handleDeleteAutomation(id: string) {
    const res = await authFetch(`/api/automations/${encodeURIComponent(id)}`, { method: "DELETE" });
    if (res.ok) refreshAll();
  }

  async function handleRevokeCompanion(id: string) {
    await authFetch(`/api/companions/${encodeURIComponent(id)}/revoke`, { method: "POST" });
    setBanner("Companion access revoked.");
    refreshAll();
  }

  async function handleRevokeSession(id: string, isCurrent: boolean) {
    await authFetch(`/api/sessions/${encodeURIComponent(id)}`, { method: "DELETE" });
    if (isCurrent) {
      setToken(null);
      setBanner("Current dashboard session revoked.");
      return;
    }
    setBanner(`Session ${id} revoked.`);
    refreshAll();
  }

  async function handleUpdatePrivacy(patch: Partial<PrivacySettings>) {
    const res = await authFetch("/api/privacy", {
      method: "PATCH",
      body: JSON.stringify(patch)
    });
    if (res.ok) {
      const data = await res.json();
      setPrivacy(data.privacy);
      setBanner("Privacy & security policy updated.");
      refreshAll();
    }
  }

  async function handleExportBackup() {
    const res = await authFetch("/api/backup/export");
    if (res.ok) {
      setBackupJson(JSON.stringify(await res.json(), null, 2));
      setBanner("Snapshot exported. Encrypt with AES-256-GCM before storing offsite.");
      refreshAll();
    }
  }

  async function handleRestoreBackup() {
    if (!restoreJson.trim()) return;
    try {
      const parsed = JSON.parse(restoreJson);
      const res = await authFetch("/api/backup/restore", {
        method: "POST",
        body: JSON.stringify(parsed)
      });
      const data = await res.json();
      if (!res.ok) {
        setBanner(data.error ?? "Snapshot restore failed.");
        return;
      }
      setRestoreJson("");
      setBanner(
        `Restored ${data.counts.devices} device(s), ${data.counts.rooms} room(s), ${data.counts.groups} group(s), ${data.counts.automations} automation(s). Pairing reset to Unverified.`
      );
      refreshAll();
    } catch {
      setBanner("Invalid JSON snapshot.");
    }
  }

  async function handleDisconnectAll() {
    await authFetch("/api/security/disconnect-all", { method: "POST" });
    setToken(null);
    setBanner("All dashboard sessions and companions were disconnected.");
  }

  async function handleLogout() {
    try {
      await authFetch("/api/auth/logout", { method: "POST" });
    } catch {
      // ignore
    }
    setToken(null);
  }

  if (!token) {
    return (
      <main style={styles.authPage}>
        <form onSubmit={handleAuthSubmit} style={styles.authCard}>
          <h1 style={styles.goldTitle}>ALL IN ONE REMOTE</h1>
          <p style={styles.muted}>
            {requiresSetup
              ? "First-run setup: create an admin passcode (8+ characters) for this local management console."
              : "Enter your admin passcode to manage devices, rooms, groups, automations, companions, security, and audit logs."}
          </p>
          <input
            type="password"
            placeholder={requiresSetup ? "Create admin passcode (min 8 chars)" : "Admin passcode"}
            value={passcode}
            onChange={(e) => setPasscode(e.target.value)}
            style={styles.input}
          />
          {authError && <p style={styles.errorText}>{authError}</p>}
          <button type="submit" disabled={passcode.length < 8} style={styles.goldBtn}>
            {requiresSetup ? "Initialize Admin Passcode" : "Sign In"}
          </button>
          <p style={{ ...styles.muted, fontSize: 12, marginTop: 14 }}>
            Local management API mode. Android Main App has Firestore Cloud Sync provisioned; Web SDK sync is pending.
          </p>
        </form>
      </main>
    );
  }

  const tabs: { key: TabKey; label: string }[] = [
    { key: "devices", label: "DEVICES" },
    { key: "rooms", label: "ROOMS" },
    { key: "groups", label: "GROUPS" },
    { key: "automations", label: "AUTOMATIONS" },
    { key: "companions", label: "COMPANIONS" },
    { key: "security", label: "SECURITY & PRIVACY" },
    { key: "history", label: "HISTORY" },
    { key: "backup", label: "BACKUP" },
    { key: "account", label: "ACCOUNT" }
  ];

  return (
    <main style={styles.page}>
      <header style={styles.header}>
        <div>
          <h1 style={styles.goldTitle}>ALL IN ONE REMOTE — Web Console</h1>
          <p style={styles.muted}>
            Protocol v{status?.protocolVersion ?? "1.0.0"} • Authenticated session (token held in memory only • zero public control routes)
          </p>
        </div>
        <div style={{ display: "flex", gap: 8 }}>
          <button onClick={handleLogout} style={styles.outlineBtn}>Sign Out</button>
          <button onClick={handleDisconnectAll} style={styles.dangerBtn}>Disconnect All</button>
        </div>
      </header>

      {banner && <div style={styles.banner}>{banner}</div>}

      <nav style={styles.nav}>
        {tabs.map((t) => (
          <button
            key={t.key}
            onClick={() => setActiveTab(t.key)}
            style={activeTab === t.key ? styles.tabActive : styles.tab}
          >
            {t.label}
          </button>
        ))}
      </nav>

      {activeTab === "devices" && (
        <section>
          <form onSubmit={handleAddDevice} style={styles.inlineForm}>
            <input
              placeholder="New device display name"
              value={newDeviceName}
              onChange={(e) => setNewDeviceName(e.target.value)}
              style={{ ...styles.input, marginBottom: 0, flex: 1 }}
            />
            <button type="submit" style={styles.goldBtnCompact}>Add Device</button>
          </form>
          <div style={styles.grid}>
            {devices.map((d) => (
              <article key={d.id} style={styles.card}>
                <h3 style={{ margin: "0 0 6px" }}>{d.name}</h3>
                <div style={styles.muted}>{d.protocol} • {d.role}</div>
                <div style={{ marginTop: 8, color: "#E5A93C", fontSize: 13 }}>
                  {d.compatStatus} • {d.paired ? "Paired" : "Unpaired"} • {d.online ? "Online" : "Offline"}
                </div>
                <button onClick={() => handleDeleteDevice(d.id)} style={{ ...styles.outlineBtn, marginTop: 12 }}>
                  Remove
                </button>
              </article>
            ))}
          </div>
        </section>
      )}

      {activeTab === "rooms" && (
        <section>
          <form onSubmit={handleAddRoom} style={styles.inlineForm}>
            <input
              placeholder="New room name (e.g., Bedroom, Kitchen)"
              value={newRoomName}
              onChange={(e) => setNewRoomName(e.target.value)}
              style={{ ...styles.input, marginBottom: 0, flex: 1 }}
            />
            <button type="submit" style={styles.goldBtnCompact}>Add Room</button>
          </form>
          <div style={styles.grid}>
            {rooms.map((r) => (
              <article key={r.id} style={styles.card}>
                <h3 style={{ margin: "0 0 4px" }}>{r.name}</h3>
                <p style={styles.muted}>{r.deviceIds.length} assigned device(s)</p>
                <button onClick={() => handleDeleteRoom(r.id)} style={styles.outlineBtn}>Remove</button>
              </article>
            ))}
          </div>
        </section>
      )}

      {activeTab === "groups" && (
        <section>
          <form onSubmit={handleAddGroup} style={styles.inlineForm}>
            <input
              placeholder="New group name"
              value={newGroupName}
              onChange={(e) => setNewGroupName(e.target.value)}
              style={{ ...styles.input, marginBottom: 0, flex: 1 }}
            />
            <button type="submit" style={styles.goldBtnCompact}>Create Group</button>
          </form>
          <div style={styles.grid}>
            {groups.map((g) => (
              <article key={g.id} style={styles.card}>
                <h3 style={{ margin: 0 }}>{g.name}</h3>
                <p style={styles.muted}>{g.memberIds.length} member(s)</p>
                <button onClick={() => handleDeleteGroup(g.id)} style={styles.outlineBtn}>Remove</button>
              </article>
            ))}
          </div>
        </section>
      )}

      {activeTab === "automations" && (
        <section>
          <form onSubmit={handleAddAutomation} style={styles.inlineForm}>
            <input
              placeholder="New automation name"
              value={newAutoName}
              onChange={(e) => setNewAutoName(e.target.value)}
              style={{ ...styles.input, marginBottom: 0, flex: 1 }}
            />
            <button type="submit" style={styles.goldBtnCompact}>Create Rule</button>
          </form>
          <div style={styles.grid}>
            {automations.map((a) => (
              <article key={a.id} style={styles.card}>
                <h3 style={{ margin: "0 0 4px" }}>{a.name}</h3>
                <div style={styles.muted}>{a.mode} • {a.enabled ? "Enabled" : "Paused"}</div>
                <div style={{ display: "flex", gap: 8, marginTop: 12 }}>
                  <button onClick={() => handleToggleAutomation(a)} style={styles.outlineBtn}>
                    {a.enabled ? "Pause" : "Enable"}
                  </button>
                  <button onClick={() => handleDeleteAutomation(a.id)} style={styles.outlineBtn}>
                    Remove
                  </button>
                </div>
              </article>
            ))}
          </div>
        </section>
      )}

      {activeTab === "companions" && (
        <section style={styles.grid}>
          {companions.map((c) => (
            <article key={c.id} style={styles.card}>
              <h3 style={{ margin: "0 0 6px" }}>{c.name}</h3>
              <div style={styles.muted}>{c.role} • {c.status}</div>
              <div style={{ fontSize: 12, marginTop: 6 }}>Scopes: {c.scopes.join(", ")}</div>
              <button onClick={() => handleRevokeCompanion(c.id)} style={{ ...styles.dangerBtn, marginTop: 12 }}>
                Revoke Access
              </button>
            </article>
          ))}
        </section>
      )}

      {activeTab === "security" && (
        <section style={{ display: "grid", gap: 16 }}>
          <article style={styles.card}>
            <h3 style={{ marginTop: 0 }}>Privacy &amp; Safety Controls</h3>
            <label style={styles.checkRow}>
              <input
                type="checkbox"
                checked={privacy.twoStepSensitive}
                onChange={(e) => handleUpdatePrivacy({ twoStepSensitive: e.target.checked })}
              />
              <span>Require two-step confirmation for sensitive actions (lock, disconnect, power)</span>
            </label>
            <label style={styles.checkRow}>
              <input
                type="checkbox"
                checked={privacy.lowBandwidthMode}
                onChange={(e) => handleUpdatePrivacy({ lowBandwidthMode: e.target.checked })}
              />
              <span>Low-bandwidth mode (reduces companion telemetry frequency)</span>
            </label>
            <div style={{ display: "flex", alignItems: "center", gap: 10, marginTop: 10 }}>
              <span style={styles.muted}>Audit retention (days):</span>
              <select
                value={privacy.retentionDays}
                onChange={(e) => handleUpdatePrivacy({ retentionDays: Number(e.target.value) })}
                style={styles.select}
              >
                {[7, 30, 90, 180, 365].map((days) => (
                  <option key={days} value={days}>{days}</option>
                ))}
              </select>
            </div>
          </article>

          <article style={styles.card}>
            <h3 style={{ marginTop: 0 }}>Active Dashboard Sessions (Masked IDs)</h3>
            <p style={styles.muted}>Raw Bearer tokens are never exposed by the API or persisted in browser storage.</p>
            <div style={{ display: "grid", gap: 8 }}>
              {sessions.map((s) => (
                <div key={s.id} style={styles.sessionRow}>
                  <div>
                    <strong>{s.id}</strong>{" "}
                    <span style={styles.muted}>
                      ({s.role}{s.isCurrent ? " • current" : ""} • expires {s.expiresAtUtc})
                    </span>
                  </div>
                  <button onClick={() => handleRevokeSession(s.id, s.isCurrent)} style={styles.dangerBtn}>
                    Revoke
                  </button>
                </div>
              ))}
            </div>
          </article>
        </section>
      )}

      {activeTab === "history" && (
        <section style={{ display: "grid", gap: 8 }}>
          {history.map((h) => (
            <article key={h.id} style={styles.card}>
              <strong>{h.eventType}</strong> <span style={styles.muted}>({h.outcome} • {h.timestampUtc})</span>
              <div style={styles.muted}>{h.detail}</div>
            </article>
          ))}
        </section>
      )}

      {activeTab === "backup" && (
        <section style={{ display: "grid", gap: 16 }}>
          <article style={styles.card}>
            <h3 style={{ marginTop: 0 }}>Configuration Snapshot Export</h3>
            <p style={styles.muted}>
              Exports devices, rooms, groups, automations, and privacy settings as JSON (zero pairing PINs or HMAC secrets). For encrypted offsite storage, use AES-256-GCM in the Android Main App.
            </p>
            <button onClick={handleExportBackup} style={styles.goldBtnCompact}>Generate Snapshot</button>
            {backupJson && <pre style={styles.pre}>{backupJson}</pre>}
          </article>

          <article style={styles.card}>
            <h3 style={{ marginTop: 0 }}>Validate &amp; Restore Snapshot</h3>
            <p style={styles.muted}>
              Restored devices are forced to Unpaired / Offline / Unverified so untrusted snapshots cannot inherit session keys or control trust.
            </p>
            <textarea
              rows={6}
              placeholder='Paste a version "1.0.0" JSON snapshot here…'
              value={restoreJson}
              onChange={(e) => setRestoreJson(e.target.value)}
              style={{ ...styles.input, fontFamily: "monospace", fontSize: 12 }}
            />
            <button onClick={handleRestoreBackup} disabled={!restoreJson.trim()} style={styles.goldBtnCompact}>
              Validate &amp; Restore
            </button>
          </article>
        </section>
      )}

      {activeTab === "account" && (
        <section style={styles.grid}>
          <article style={styles.card}>
            <h3 style={{ marginTop: 0 }}>Web Console Mode</h3>
            <p style={styles.muted}>Local-only management API bound to 127.0.0.1 with scrypt owner passcode and in-memory Bearer sessions.</p>
            <div style={{ color: "#E5A93C", fontSize: 13 }}>
              Devices: {status?.counts.devices ?? devices.length} • Rooms: {status?.counts.rooms ?? rooms.length} • Sessions: {status?.counts.activeDashboardSessions ?? sessions.length}
            </div>
          </article>
          <article style={styles.card}>
            <h3 style={{ marginTop: 0 }}>Cloud Sync Status</h3>
            <p style={styles.muted}>
              Android Main App Firestore Cloud Sync: <strong>{status?.androidCloudSyncProvisioned ? "Provisioned" : "Pending"}</strong>
            </p>
            <p style={styles.muted}>
              Web Dashboard Firestore SDK Sync: <strong>{status?.firestoreCloudSync ? "Connected" : "Pending (local-only mode)"}</strong>
            </p>
            <p style={styles.muted}>{status?.note}</p>
          </article>
        </section>
      )}
    </main>
  );
}

const styles: Record<string, React.CSSProperties> = {
  authPage: { background: "#0A0B0D", color: "#F3EFE6", minHeight: "100vh", display: "grid", placeItems: "center", fontFamily: "system-ui", padding: 16 },
  authCard: { border: "1px solid #2D323E", borderRadius: 18, padding: 28, maxWidth: 420, width: "100%", background: "#121418" },
  page: { background: "#0A0B0D", color: "#F3EFE6", minHeight: "100vh", padding: 24, fontFamily: "system-ui" },
  header: { display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 12, borderBottom: "1px solid #2D323E", paddingBottom: 16 },
  goldTitle: { color: "#D4AF37", margin: 0 },
  muted: { color: "#9B968B", fontSize: 13 },
  errorText: { color: "#FFB4AB", fontSize: 13 },
  banner: { marginTop: 12, padding: 12, borderRadius: 10, background: "#1B2029", border: "1px solid #D4AF37", fontSize: 13 },
  nav: { display: "flex", flexWrap: "wrap", gap: 8, margin: "18px 0" },
  tab: { padding: "8px 14px", borderRadius: 999, background: "#121418", color: "#9B968B", border: "1px solid #2D323E", cursor: "pointer" },
  tabActive: { padding: "8px 14px", borderRadius: 999, background: "#D4AF37", color: "#191303", border: "1px solid #D4AF37", fontWeight: 700, cursor: "pointer" },
  inlineForm: { display: "flex", gap: 8, marginBottom: 16 },
  grid: { display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(260px, 1fr))", gap: 14 },
  card: { background: "#121418", border: "1px solid #2D323E", borderRadius: 14, padding: 16 },
  input: { width: "100%", padding: 12, borderRadius: 10, border: "1px solid #2D323E", background: "#0A0B0D", color: "#F3EFE6", marginBottom: 12, boxSizing: "border-box" },
  goldBtn: { width: "100%", padding: 12, borderRadius: 10, background: "#D4AF37", color: "#191303", fontWeight: 700, border: "none", cursor: "pointer" },
  goldBtnCompact: { padding: "10px 18px", borderRadius: 10, background: "#D4AF37", color: "#191303", fontWeight: 700, border: "none", cursor: "pointer" },
  outlineBtn: { padding: "8px 14px", borderRadius: 10, background: "transparent", color: "#F3EFE6", border: "1px solid #2D323E", cursor: "pointer" },
  dangerBtn: { padding: "8px 14px", borderRadius: 10, background: "#3B1517", color: "#FFB4AB", border: "1px solid #E05252", cursor: "pointer" },
  checkRow: { display: "flex", alignItems: "center", gap: 10, marginTop: 8, fontSize: 13, cursor: "pointer" },
  select: { background: "#0A0B0D", color: "#F3EFE6", border: "1px solid #2D323E", borderRadius: 8, padding: "6px 10px" },
  sessionRow: { display: "flex", justifyContent: "space-between", alignItems: "center", gap: 12, flexWrap: "wrap", padding: "10px 12px", borderRadius: 10, border: "1px solid #2D323E", background: "#0A0B0D", fontSize: 13 },
  pre: { marginTop: 12, padding: 12, borderRadius: 10, background: "#0A0B0D", border: "1px solid #2D323E", overflowX: "auto", fontSize: 12 }
};
