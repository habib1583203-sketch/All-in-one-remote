import React, { useCallback, useEffect, useState } from "react";
import "./styles.css";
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
import { VideoReceiverPanel } from "./components/VideoReceiverPanel";

type TabKey =
  | "devices"
  | "rooms"
  | "groups"
  | "automations"
  | "companions"
  | "live_screen"
  | "security"
  | "history"
  | "backup"
  | "updates"
  | "account";

const ECOSYSTEM_VERSION = "1.0.0";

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
      <main className="auth-page">
        <form onSubmit={handleAuthSubmit} className="auth-card">
          <div className="brand-mark">Ecosystem Console • v{ECOSYSTEM_VERSION}</div>
          <h1 className="gold-title" style={{ fontSize: 26, marginBottom: 8 }}>ALL IN ONE REMOTE</h1>
          <p className="muted" style={{ marginTop: 0, marginBottom: 20 }}>
            {requiresSetup
              ? "First-run setup: create an admin passcode (8+ characters) for this local management console."
              : "Enter your admin passcode to manage devices, rooms, groups, automations, companions, security, updates, and audit logs."}
          </p>
          <label htmlFor="admin-passcode" className="muted" style={{ display: "block", marginBottom: 6 }}>
            Admin Passcode
          </label>
          <input
            id="admin-passcode"
            type="password"
            placeholder={requiresSetup ? "Create admin passcode (min 8 chars)" : "Enter admin passcode"}
            value={passcode}
            onChange={(e) => setPasscode(e.target.value)}
            className="input"
            style={{ marginBottom: 14 }}
          />
          {authError && <p className="error-text" role="alert">{authError}</p>}
          <button type="submit" disabled={passcode.length < 8} className="btn btn-gold btn-full">
            {requiresSetup ? "Initialize Admin Passcode" : "Sign In"}
          </button>
          <p className="muted" style={{ fontSize: 12, marginTop: 16, marginBottom: 0 }}>
            Local management API bound to 127.0.0.1. Bearer tokens stay in memory only and are never written to browser storage.
          </p>
        </form>
      </main>
    );
  }

  const tabs: { key: TabKey; label: string; count?: number }[] = [
    { key: "devices", label: "Devices", count: devices.length },
    { key: "rooms", label: "Rooms", count: rooms.length },
    { key: "groups", label: "Groups", count: groups.length },
    { key: "automations", label: "Automations", count: automations.length },
    { key: "companions", label: "Companions", count: companions.length },
    { key: "live_screen", label: "Live Screen" },
    { key: "security", label: "Security & Privacy", count: sessions.length },
    { key: "history", label: "History", count: history.length },
    { key: "backup", label: "Backup" },
    { key: "updates", label: "Updates" },
    { key: "account", label: "Account" }
  ];

  const activeTabMeta = tabs.find((t) => t.key === activeTab) ?? tabs[0];

  return (
    <div className="shell">
      <aside className="sidebar" aria-label="Console navigation">
        <div className="sidebar-brand">
          <div className="brand-mark" style={{ marginBottom: 10 }}>Ultimate Global</div>
          <h1>ALL IN ONE REMOTE</h1>
          <div className="muted">Web Console • v{ECOSYSTEM_VERSION}</div>
        </div>

        <nav className="sidebar-nav" role="tablist" aria-label="Management sections">
          {tabs.map((t) => (
            <button
              key={t.key}
              type="button"
              role="tab"
              aria-selected={activeTab === t.key}
              className={`nav-item${activeTab === t.key ? " active" : ""}`}
              onClick={() => setActiveTab(t.key)}
            >
              <span>{t.label}</span>
              {typeof t.count === "number" && <span className="nav-badge">{t.count}</span>}
            </button>
          ))}
        </nav>

        <div className="sidebar-footer">
          <button type="button" onClick={handleLogout} className="btn btn-outline">Sign Out</button>
          <button type="button" onClick={handleDisconnectAll} className="btn btn-danger">Disconnect All</button>
        </div>
      </aside>

      <main className="content">
        <header className="topbar">
          <div>
            <h2>{activeTabMeta.label}</h2>
            <p className="muted" style={{ margin: 0 }}>
              Protocol v{status?.protocolVersion ?? "1.0.0"} • Authenticated in-memory session • Zero public control endpoints
            </p>
          </div>
          <div className="topbar-actions">
            <span className="status-chip emerald">API Localhost</span>
            <span className="status-chip gold">v{ECOSYSTEM_VERSION}</span>
            <button type="button" onClick={refreshAll} className="btn btn-outline" aria-label="Refresh console data">
              Refresh
            </button>
          </div>
        </header>

        <section className="kpi-grid" aria-label="Ecosystem summary">
          <div className="kpi-card">
            <div className="kpi-label">Devices</div>
            <div className="kpi-value gold">{status?.counts.devices ?? devices.length}</div>
          </div>
          <div className="kpi-card">
            <div className="kpi-label">Rooms</div>
            <div className="kpi-value">{status?.counts.rooms ?? rooms.length}</div>
          </div>
          <div className="kpi-card">
            <div className="kpi-label">Automations</div>
            <div className="kpi-value">{automations.length}</div>
          </div>
          <div className="kpi-card">
            <div className="kpi-label">Active Sessions</div>
            <div className="kpi-value emerald">{status?.counts.activeDashboardSessions ?? sessions.length}</div>
          </div>
          <div className="kpi-card">
            <div className="kpi-label">Protocol</div>
            <div className="kpi-value">v{status?.protocolVersion ?? "1.0.0"}</div>
          </div>
        </section>

        {banner && (
          <div className="banner" role="status">
            <span>{banner}</span>
            <button type="button" className="btn btn-outline" onClick={() => setBanner(null)} aria-label="Dismiss message">
              Dismiss
            </button>
          </div>
        )}

        {activeTab === "devices" && (
          <section>
            <form onSubmit={handleAddDevice} className="inline-form">
              <input
                aria-label="New device display name"
                placeholder="New device display name"
                value={newDeviceName}
                onChange={(e) => setNewDeviceName(e.target.value)}
                className="input"
              />
              <button type="submit" className="btn btn-gold">Add Device</button>
            </form>
            <div className="card-grid">
              {devices.map((d) => (
                <article key={d.id} className={`card${d.paired ? " gold-edge" : ""}`}>
                  <h3>{d.name}</h3>
                  <div className="muted">{d.protocol} • {d.role}</div>
                  <div className="card-actions" style={{ marginTop: 10 }}>
                    <span className={`status-chip${d.paired ? " emerald" : " amber"}`}>
                      {d.paired ? "Paired" : "Unpaired"}
                    </span>
                    <span className="status-chip">{d.compatStatus}</span>
                    <span className="status-chip">{d.online ? "Online" : "Offline"}</span>
                  </div>
                  <div className="card-actions">
                    <button type="button" onClick={() => handleDeleteDevice(d.id)} className="btn btn-outline">
                      Remove
                    </button>
                  </div>
                </article>
              ))}
            </div>
          </section>
        )}

        {activeTab === "rooms" && (
          <section>
            <form onSubmit={handleAddRoom} className="inline-form">
              <input
                aria-label="New room name"
                placeholder="New room name (e.g., Bedroom, Kitchen)"
                value={newRoomName}
                onChange={(e) => setNewRoomName(e.target.value)}
                className="input"
              />
              <button type="submit" className="btn btn-gold">Add Room</button>
            </form>
            <div className="card-grid">
              {rooms.map((r) => (
                <article key={r.id} className="card">
                  <h3>{r.name}</h3>
                  <p className="muted">{r.deviceIds.length} assigned device(s)</p>
                  <button type="button" onClick={() => handleDeleteRoom(r.id)} className="btn btn-outline">
                    Remove
                  </button>
                </article>
              ))}
            </div>
          </section>
        )}

        {activeTab === "groups" && (
          <section>
            <form onSubmit={handleAddGroup} className="inline-form">
              <input
                aria-label="New group name"
                placeholder="New group name"
                value={newGroupName}
                onChange={(e) => setNewGroupName(e.target.value)}
                className="input"
              />
              <button type="submit" className="btn btn-gold">Create Group</button>
            </form>
            <div className="card-grid">
              {groups.map((g) => (
                <article key={g.id} className="card">
                  <h3>{g.name}</h3>
                  <p className="muted">{g.memberIds.length} member(s)</p>
                  <button type="button" onClick={() => handleDeleteGroup(g.id)} className="btn btn-outline">
                    Remove
                  </button>
                </article>
              ))}
            </div>
          </section>
        )}

        {activeTab === "automations" && (
          <section>
            <form onSubmit={handleAddAutomation} className="inline-form">
              <input
                aria-label="New automation name"
                placeholder="New automation name"
                value={newAutoName}
                onChange={(e) => setNewAutoName(e.target.value)}
                className="input"
              />
              <button type="submit" className="btn btn-gold">Create Rule</button>
            </form>
            <div className="card-grid">
              {automations.map((a) => (
                <article key={a.id} className={`card${a.enabled ? " gold-edge" : ""}`}>
                  <h3>{a.name}</h3>
                  <div className="muted">{a.mode}</div>
                  <div style={{ marginTop: 8 }}>
                    <span className={`status-chip${a.enabled ? " emerald" : ""}`}>
                      {a.enabled ? "Enabled" : "Paused"}
                    </span>
                  </div>
                  <div className="card-actions">
                    <button type="button" onClick={() => handleToggleAutomation(a)} className="btn btn-outline">
                      {a.enabled ? "Pause" : "Enable"}
                    </button>
                    <button type="button" onClick={() => handleDeleteAutomation(a.id)} className="btn btn-outline">
                      Remove
                    </button>
                  </div>
                </article>
              ))}
            </div>
          </section>
        )}

        {activeTab === "companions" && (
          <section className="card-grid">
            {companions.map((c) => (
              <article key={c.id} className="card">
                <h3>{c.name}</h3>
                <div className="muted">{c.role} • {c.status}</div>
                <div className="muted" style={{ marginTop: 8 }}>Scopes: {c.scopes.join(", ")}</div>
                <div className="card-actions">
                  <button type="button" onClick={() => handleRevokeCompanion(c.id)} className="btn btn-danger">
                    Revoke Access
                  </button>
                </div>
              </article>
            ))}
          </section>
        )}

        {activeTab === "live_screen" && (
          <VideoReceiverPanel authFetch={authFetch} />
        )}

        {activeTab === "security" && (
          <section className="stack">
            <article className="card">
              <h3>Privacy &amp; Safety Controls</h3>
              <label className="check-row">
                <input
                  type="checkbox"
                  checked={privacy.twoStepSensitive}
                  onChange={(e) => handleUpdatePrivacy({ twoStepSensitive: e.target.checked })}
                />
                <span>Require two-step confirmation for sensitive actions (lock, disconnect, power)</span>
              </label>
              <label className="check-row">
                <input
                  type="checkbox"
                  checked={privacy.lowBandwidthMode}
                  onChange={(e) => handleUpdatePrivacy({ lowBandwidthMode: e.target.checked })}
                />
                <span>Low-bandwidth mode (reduces companion telemetry frequency)</span>
              </label>
              <div style={{ display: "flex", alignItems: "center", gap: 10, marginTop: 14 }}>
                <label htmlFor="retention-days" className="muted">Audit retention (days):</label>
                <select
                  id="retention-days"
                  value={privacy.retentionDays}
                  onChange={(e) => handleUpdatePrivacy({ retentionDays: Number(e.target.value) })}
                  className="select"
                >
                  {[7, 30, 90, 180, 365].map((days) => (
                    <option key={days} value={days}>{days}</option>
                  ))}
                </select>
              </div>
            </article>

            <article className="card">
              <h3>Active Dashboard Sessions (Masked IDs)</h3>
              <p className="muted">Raw Bearer tokens are never exposed by the API or persisted in browser storage.</p>
              <div className="stack" style={{ gap: 8 }}>
                {sessions.map((s) => (
                  <div key={s.id} className="session-row">
                    <div>
                      <strong>{s.id}</strong>{" "}
                      <span className="muted">
                        ({s.role}{s.isCurrent ? " • current" : ""} • expires {s.expiresAtUtc})
                      </span>
                    </div>
                    <button type="button" onClick={() => handleRevokeSession(s.id, s.isCurrent)} className="btn btn-danger">
                      Revoke
                    </button>
                  </div>
                ))}
              </div>
            </article>
          </section>
        )}

        {activeTab === "history" && (
          <section className="stack" style={{ gap: 10 }}>
            {history.map((h) => (
              <article key={h.id} className="card">
                <div style={{ display: "flex", justifyContent: "space-between", flexWrap: "wrap", gap: 8 }}>
                  <strong>{h.eventType}</strong>
                  <span className="status-chip">{h.outcome}</span>
                </div>
                <div className="muted" style={{ marginTop: 4 }}>{h.timestampUtc}</div>
                <div className="muted" style={{ marginTop: 6 }}>{h.detail}</div>
              </article>
            ))}
          </section>
        )}

        {activeTab === "backup" && (
          <section className="stack">
            <article className="card">
              <h3>Configuration Snapshot Export</h3>
              <p className="muted">
                Exports devices, rooms, groups, automations, and privacy settings as JSON (zero pairing PINs or HMAC secrets). For encrypted offsite storage, use AES-256-GCM in the Android Main App.
              </p>
              <button type="button" onClick={handleExportBackup} className="btn btn-gold">Generate Snapshot</button>
              {backupJson && <pre className="pre">{backupJson}</pre>}
            </article>

            <article className="card">
              <h3>Validate &amp; Restore Snapshot</h3>
              <p className="muted">
                Restored devices are forced to Unpaired / Offline / Unverified so untrusted snapshots cannot inherit session keys or control trust.
              </p>
              <textarea
                aria-label="JSON snapshot to restore"
                rows={6}
                placeholder='Paste a version "1.0.0" JSON snapshot here…'
                value={restoreJson}
                onChange={(e) => setRestoreJson(e.target.value)}
                className="input"
                style={{ fontFamily: "monospace", fontSize: 12, marginBottom: 12 }}
              />
              <button type="button" onClick={handleRestoreBackup} disabled={!restoreJson.trim()} className="btn btn-gold">
                Validate &amp; Restore
              </button>
            </article>
          </section>
        )}

        {activeTab === "updates" && (
          <section className="card-grid">
            <article className="card gold-edge">
              <h3>Ecosystem Release Version</h3>
              <p className="muted">
                All four components share protocol v{status?.protocolVersion ?? "1.0.0"} and semantic version tracking via <code>VERSION.json</code>.
              </p>
              <div className="card-actions" style={{ marginTop: 10 }}>
                <span className="status-chip gold">Version v{ECOSYSTEM_VERSION}</span>
                <span className="status-chip">Channel: stable</span>
              </div>
            </article>

            <article className="card">
              <h3>GitHub Actions CI/CD Automation</h3>
              <p className="muted">
                Workflows included: <code>ci.yml</code> (Android Main, Companion, Windows Receiver, Web Dashboard, Security Scan), <code>release.yml</code> (signed APKs or clearly-labeled UNSIGNED fallback + <code>SHA256SUMS.txt</code>), and <code>version-bump.yml</code>.
              </p>
              <span className="status-chip amber">Set GitHub repo slug to activate live checks</span>
            </article>

            <article className="card">
              <h3>Android Verified Self-Update</h3>
              <p className="muted">
                The Android Main App checks official GitHub Releases over HTTPS, verifies SHA-256, package identity, and signing certificate compatibility, and never installs silently.
              </p>
              <span className="status-chip emerald">SHA-256 + Cert Check Enabled</span>
            </article>
          </section>
        )}

        {activeTab === "account" && (
          <section className="card-grid">
            <article className="card">
              <h3>Web Console Mode</h3>
              <p className="muted">Local-only management API bound to 127.0.0.1 with scrypt owner passcode and in-memory Bearer sessions.</p>
              <div className="card-actions" style={{ marginTop: 10 }}>
                <span className="status-chip gold">Devices: {status?.counts.devices ?? devices.length}</span>
                <span className="status-chip">Rooms: {status?.counts.rooms ?? rooms.length}</span>
                <span className="status-chip emerald">Sessions: {status?.counts.activeDashboardSessions ?? sessions.length}</span>
              </div>
            </article>
            <article className="card">
              <h3>Cloud Sync Status</h3>
              <p className="muted">
                Android Main App Firestore Cloud Sync: <strong>{status?.androidCloudSyncProvisioned ? "Provisioned" : "Pending"}</strong>
              </p>
              <p className="muted">
                Web Dashboard Firestore SDK Sync: <strong>{status?.firestoreCloudSync ? "Connected" : "Pending (local-only mode)"}</strong>
              </p>
              <p className="muted">{status?.note}</p>
            </article>
          </section>
        )}
      </main>
    </div>
  );
}
