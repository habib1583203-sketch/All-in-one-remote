export interface PeerDevice {
  id: string;
  name: string;
  role: "main" | "windows_receiver" | "android_companion" | "appliance";
  protocol: string;
  compatStatus: string;
  online: boolean;
  paired: boolean;
}

export interface DeviceGroup {
  id: string;
  name: string;
  memberIds: string[];
}

export interface AutomationRule {
  id: string;
  name: string;
  mode: "SEQUENTIAL" | "PARALLEL";
  enabled: boolean;
  actions: string[];
}

export interface CompanionPeer {
  id: string;
  name: string;
  role: string;
  status: string;
  scopes: string[];
}

export interface AuditEntry {
  id: string;
  eventType: string;
  actor: string;
  outcome: string;
  detail: string;
  timestampUtc: string;
}

export interface RoomItem {
  id: string;
  name: string;
  deviceIds: string[];
}

export interface SessionSummary {
  id: string;
  role: string;
  createdAtUtc: string;
  expiresAtUtc: string;
  isCurrent: boolean;
}

export interface PrivacySettings {
  lowBandwidthMode: boolean;
  twoStepSensitive: boolean;
  retentionDays: number;
}

export interface DashboardStatus {
  protocolVersion: string;
  firestoreCloudSync: boolean;
  androidCloudSyncProvisioned: boolean;
  note: string;
  counts: {
    devices: number;
    rooms: number;
    groups: number;
    automations: number;
    activeDashboardSessions: number;
  };
}

