# Architecture & Integration Guide — ALL IN ONE REMOTE

## 1. Four-Component Ecosystem

```
┌────────────────────────┐   WSS + HMAC-SHA256 (v1.0.0)   ┌────────────────────────┐
│   Android Main App     │◀──────────────────────────────▶│  Windows PC Receiver   │
│  (:app, Compose M3)    │                                │  (C# / .NET 8)         │
│  Room v3 + DataStore   │                                │  HttpListener + Win32  │
└───────────┬────────────┘                                └────────────────────────┘
            │
            │ WSS + HMAC-SHA256 (v1.0.0)                  ┌────────────────────────┐
            ├────────────────────────────────────────────▶│ Android Companion App  │
            │                                             │ (:android-companion)   │
            │                                             │ MediaProjection consent│
            │ Firebase Auth (Google Sign-In) + App Check  └────────────────────────┘
            ├────────────────────────────────────────────▶ Dedicated Named Firestore
            │   /apps/all_in_one_remote/users/{uid}       (ai-studio-android-...)
            │
┌───────────┴────────────┐
│ Web Management Console │  scrypt owner passcode + in-memory Bearer token
│ (web-dashboard/)       │  Local-only bind 127.0.0.1:8787 (Web Firestore SDK pending)
└────────────────────────┘
```

---

## 2. Central Remote Engine & Command Flow

```
User Command (Touch / Voice / Text / Automation)
  → AI (Firebase AI Logic) or Offline LocalCommandInterpreter
  → Compatibility Validation (Protocol, hardware capability, honest status)
  → Permission Validation (Role check + Scope check + Two-step sensitive confirmation)
  → Central Remote Engine (Device, Discovery, Connection, Protocol, Command, Multi-Task)
  → Protocol Adapter (IR / Wi-Fi mDNS / SSDP / BT / BLE / Signed WSS)
  → Target Device
  → Acknowledgement (Mutual constant-time HMAC-SHA256 check on WSS replies)
  → Result Verification (Never reports success without confirmation)
  → History Record + User Notification (Toast / Snackbar / TTS)
```

### Engine Module Mapping
| Logical Module | Implementation |
| --- | --- |
| Device Manager | `DeviceCatalogSeed.kt`, `RemoteRepository.kt`, Room `DeviceEntity` |
| Discovery Manager | `ProtocolAdapters.kt` (`discoverWifiMdns`, `discoverSsdp`, `scanBle`, `bondedBluetooth`) |
| Connection Manager | `ProtocolAdapters.kt` (OkHttp WebSocket with `MulticastLock` cleanup) |
| Protocol Manager | `shared-contracts/protocol-v1.schema.json` (v`1.0.0`) |
| Command Engine | `CentralRemoteEngine.kt` |
| Permission Manager | `CentralRemoteEngine.scopeForAction` + role/two-step gates |
| Compatibility Manager | Honest states (`Unverified`, `Limited Support`, `Requires Bridge`, never faking `TESTED_SUPPORTED`) |
| Multi-Task Engine | `CentralRemoteEngine.executeMultiTask` (`SEQUENTIAL` / `PARALLEL`, per-device fault isolation) |
| Result Manager | `CommandStatus` (`SUBMITTED`, `ACKNOWLEDGED`, `ACTION_CONFIRMED`, `ACTION_FAILED`) |
| Automation Engine | Room `AutomationEntity` + `MainViewModel` runner |
| Notification Manager | Snackbar/TTS/History hooks in `MainViewModel.kt` |
| Diagnostic Engine | `CentralRemoteEngine.diagnoseEnvironment` (protocol, connectivity, cloud sync, queue, sessions, IR/BT/BLE/STT) |
| Device Profile Database | Room v3 (`AppDatabase.kt`, non-destructive `MIGRATION_2_3`) |
| Session Manager | `TrustedSessionEntity` (Android), `ReceiverSessionHost.cs` (Windows), `CompanionSessionManager.kt` (Companion), opaque session map (Web) |

---

## 3. Shared Protocol Contract (`v1.0.0`)

All LAN/companion messages conform to `/shared-contracts/protocol-v1.schema.json`:
- **Envelope fields**: `protocolVersion` (`"1.0.0"`), `messageId`, `sessionId`, `timestampUtc`, `senderId`, `type`, `payload`, `signature`.
- **Signing**: HMAC-SHA256 Base64 computed over the **raw `"payload"` JSON object slice** using the per-session 32-byte CSPRNG secret (`hmacSecretBase64`).
- **Verification**: Constant-time comparison (`MessageDigest.isEqual` on JVM/Android, `CryptographicOperations.FixedTimeEquals` in C#, `crypto.timingSafeEqual` in Node.js).
- **Replay protection**: Deduplication window over seen `messageId` values + timestamp/session expiry check.
- **Scopes**: `view`, `media`, `volume`, `input`, `clipboard`, `file_transfer`, `power`, `security_control`.
- **Disconnect**: Authorized `DISCONNECT` bypasses input dispatch, terminates session, and returns `ACTION_CONFIRMED`.

---

## 4. Security & Privacy Architecture

- **Zero hardcoded secrets**: No API keys, admin passcodes, or OAuth client IDs in source code.
- **No stealth behavior**: Every platform requires visible user consent (Android MediaProjection prompt, Windows console `approve` command, explicit `userConsent=true` for clipboard sync, two-step confirmation for locks/power/disconnect).
- **Owner-isolated Firestore**:
  - Project ID: `gen-lang-client-0640735706`
  - Dedicated Named DB: `ai-studio-android-52e375e9-a832-44e8-9d36-43dcb0675cff`
  - Namespace: `/apps/all_in_one_remote/users/{userId}`
  - Auth: Google Sign-In via Jetpack Credential Manager only (no anonymous auth).
  - Secrets excluded: pairing PINs and `hmacSecretBase64` are blocked from cloud sync and stripped on web restore.
- **Web Dashboard**: scrypt passcode hash, 5-attempt lockout, 1h TTL sessions, in-memory Bearer token only (no `localStorage`/`sessionStorage`), masked `/api/sessions` metadata, strict CSP/CORS, 64KB body cap, sanitized backup restore forcing restored devices back to `Unpaired / Offline / Unverified`.

---

## 5. Offline vs. LAN vs. Cloud vs. Bridge Hardware Matrix

| Capability | Offline Local | LAN (Wi-Fi) | Cloud (Firestore / AI) | External Hardware Bridge |
| --- | :---: | :---: | :---: | :---: |
| UI, themes, EN/UR/PS RTL, device catalog | Yes | Yes | — | — |
| Local Room DB & offline command interpreter | Yes | — | — | — |
| mDNS / SSDP discovery | — | Yes (with MulticastLock) | — | — |
| Windows PC Receiver / Android Companion WSS | — | Yes (TLS + HMAC) | — | — |
| Google Sign-In & user-isolated sync | — | — | Yes (Android Main App) | — |
| Gemini AI natural-language commands | Fallback only | — | Yes (Firebase AI Logic) | — |
| Built-in IR blasting (TV / AC / Fan) | Yes (if phone has IR) | — | — | USB-C / Wi-Fi IR bridge required otherwise |
| Web Dashboard local management console | Yes (localhost) | Optional | Pending Web SDK | — |

---

## 6. Component Integration Status Matrix

| Pair | Wire Contract | Automated Verification | Live Hardware Verification |
| --- | --- | --- | --- |
| Android Main ↔ Shared Schema | v1.0.0 HMAC | Passed (`AllInOneEngineTest`) | Pending |
| Android Main ↔ Android Companion | v1.0.0 WSS + HMAC | Passed (both modules build & unit tests pass) | Pending two phones |
| Android Main ↔ Windows Receiver | v1.0.0 WSS + HMAC | Cross-language contract verified; C# **not compiled here** | Pending Windows 10/11 + `.NET 8` |
| Android Main ↔ Firebase Firestore | Named DB v2 rules | Passed (4/4 emulator tests) | Pending physical Google Sign-In |
| Android Main ↔ Web Dashboard | Snapshot JSON v1.0.0 + status | Passed (10/10 Node tests) | Pending live LAN browser test |
