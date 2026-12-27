# ALL IN ONE REMOTE — Ultimate Global Edition

A four-component universal device management and remote control ecosystem built with explicit consent, zero stealth features, honest hardware verification states, and owner-isolated cloud sync.

> **Important Status Notice:** Automated builds and tests pass for the **Android Main App**, **Android Phone Companion**, **Web Dashboard**, and **Firestore Security Rules**. The **Windows PC Receiver** source and 6 xUnit tests are complete but **NOT compiled in this Linux container** (requires `.NET 8 SDK` on Windows 10/11). Physical device, LAN, Bluetooth, IR, and MediaProjection tests remain **pending hardware**.

---

## Ecosystem Components

| Component | Path | Stack | Status in This Environment |
| --- | --- | --- | --- |
| **Android Main App** | `app/` (`:app`) | Kotlin, Jetpack Compose, Material 3, Room v3, DataStore, Firebase AI Logic & Firestore, GitHub Updater | **BUILT & TESTED** — Debug (`37.5 MB`) & Release unsigned (`24.7 MB`) APKs built; **22/22 unit/Robolectric tests passed**; `lintVitalRelease` passed |
| **Android Phone Companion** | `android-companion/` (`:android-companion`) | Kotlin, Jetpack Compose, OkHttp WSS, MediaProjection consent | **BUILT & TESTED** — Debug (`11.9 MB`) & Release unsigned (`8.6 MB`) APKs built; **3/3 unit tests passed**; `lintVitalRelease` passed |
| **Windows PC Receiver** | `windows-receiver/` | C#, .NET 8 (`net8.0-windows`), `HttpListener` WSS, Win32 `#if WINDOWS` | **IMPLEMENTED / BLOCKED** — Source & **6 xUnit tests ready**; **NOT compiled / NOT RUN** (`.NET 8 SDK` missing in container; CI runs on `windows-latest`) |
| **Web Management Dashboard** | `web-dashboard/` | React, TypeScript, Vite, zero-dependency Node.js ESM API | **BUILT & TESTED** — Production build succeeded (`6.70 kB` CSS, `365.66 kB` JS) & **11/11 server/contract tests passed** |
| **Shared Protocol Contract** | `shared-contracts/` | JSON Schema (`protocol-v1.schema.json`, v`1.0.0`) | **VERIFIED** — Cross-component HMAC & schema contract tests passed |
| **Firestore Security Rules** | `firestore.rules` | Firebase Rules v2 (owner-isolated, zero-trust) | **VERIFIED** — Deployed to named DB & **4/4 emulator tests passed** |
| **GitHub Actions CI/CD** | `.github/workflows/` | `ci.yml`, `release.yml`, `version-bump.yml`, `dependabot.yml`, `scripts/bump-version.mjs` | **IMPLEMENTED** — `bump-version.mjs --dry-run` passed; live workflow runs pending upload to GitHub |

**Total automated tests passing in this environment:** **40 / 40** (`0` failed, `0` skipped).

---

## Key Features Implemented

- **Central Remote Engine (`CentralRemoteEngine.kt`)**: 12 cohesive modules + Room profile DB + session manager (Device, Discovery, Connection, Protocol, Command, Permission, Compatibility, Multi-Task, Result, Automation, Notification, Diagnostics).
- **Universal Device Discovery & Control (`ProtocolAdapters.kt`)**: Wi-Fi mDNS and SSDP (with `WifiManager.MulticastLock` safely released in `finally`), Bluetooth bonded & BLE scanning, Android `ConsumerIrManager` hardware probe, and authenticated `wss://` signed envelopes with mutual constant-time HMAC-SHA256 verification.
- **Verified In-App GitHub Releases Updater (`app/src/main/java/com/example/update/`)**: HTTPS-only official GitHub Releases check, SHA-256 verification, package ID + monotonic `versionCode` + signing cert compatibility check, scoped `FileProvider`, non-intrusive popup guarded against active remote sessions, dedicated `Settings → Updates` Update Center, and release history. (Repo slug defaults to `""` until configured.)
- **Global Localization & Design**: Black & Gold Dark Theme + Professional Light Theme (Material 3), English, Urdu (RTL), and Pashto (RTL), high-contrast option, 6-tab navigation (`Home`, `Devices`, `Remote`, `AI`, `Automation`, `Settings`).
- **AI & Offline Intelligence (`GeminiRemoteAi.kt` / `LocalCommandInterpreter`)**: Firebase AI Logic with App Check + instant offline English/Urdu/Pashto command interpreter fallback.
- **Owner-Isolated Cloud Sync (`CloudSyncRepository.kt`)**: Google Sign-In via Jetpack Credential Manager, dedicated named Firestore database (`ai-studio-android-52e375e9-a832-44e8-9d36-43dcb0675cff`), revision conflict handling, offline sync queue (`pending_sync_ops`), bounded audit feed, encrypted backup metadata only (zero pairing PINs or HMAC secrets ever uploaded), and 2-step cloud account deletion.
- **Redesigned Web Dashboard Management Console**: Responsive persistent desktop sidebar (`248px`) collapsing to mobile pill navigation, KPI summary cards, first-run scrypt admin setup, in-memory Bearer tokens (zero browser storage), lockout rate limiting, strict CSP/CORS, Rooms/Groups/Automations/Devices CRUD, Companions revoke, masked Session list/revoke, Privacy & safety controls, validated Backup export/restore, **Updates** panel, and Account status.

---

## Build & Run Commands

### Android Main App & Companion (JDK 21 / Android SDK)
```bash
./gradlew :app:testDebugUnitTest :android-companion:testDebugUnitTest :app:assembleDebug :android-companion:assembleDebug --console=plain
```

### Semantic Version Bump (Dry-Run & Apply)
```bash
node scripts/bump-version.mjs patch --dry-run
node scripts/bump-version.mjs patch
```

### Web Dashboard (Node.js 22+)
```bash
cd web-dashboard
npm install
npm run build
node --test server/server.test.mjs server/contract.test.mjs
# Local-only backend API (binds 127.0.0.1:8787)
npm run start:server
# Development UI
npm run dev
```

### Firestore Security Rules (Emulator)
```bash
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

### Windows PC Receiver (Windows 10/11 with `.NET 8 SDK`)
```powershell
cd windows-receiver
dotnet test tests/WindowsReceiver.Tests.csproj
dotnet build WindowsReceiver.csproj -c Release
# Bind a TLS certificate before serving on LAN:
# netsh http add sslcert ipport=0.0.0.0:8443 certhash=<THUMBPRINT> appid={<GUID>}
dotnet run --project WindowsReceiver.csproj -- --serve --listen=https://+:8443/v1/
```

---

## Security & Free-First Highlights

- Zero hardcoded passwords, API keys, or OAuth client IDs in source files.
- No Blaze/paid billing enabled, no public deployments, no public database access.
- Every cloud path lives strictly under `/apps/all_in_one_remote/users/{userId}` inside the dedicated named Firestore database.

## Documentation

- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — Ecosystem architecture & data flows
- [`docs/GITHUB_ACTIONS.md`](docs/GITHUB_ACTIONS.md) — CI/CD workflows, secrets & mobile-only GitHub workflow
- [`docs/RELEASE_GUIDE.md`](docs/RELEASE_GUIDE.md) — Semantic versioning, signed vs. unsigned releases & updater setup
- [`docs/UPDATE_SYSTEM.md`](docs/UPDATE_SYSTEM.md) — In-app GitHub Releases updater verification chain
- [`docs/UI_DESIGN_SYSTEM.md`](docs/UI_DESIGN_SYSTEM.md) — Black & Gold / Light Material 3 & Web Console design system
- [`docs/SECURITY.md`](docs/SECURITY.md) — Security controls & static audit summary
- [`docs/LIMITATIONS_AND_QA.md`](docs/LIMITATIONS_AND_QA.md) — Full classification matrix, APK checksums & blockers
- [`docs/PHASE5_REAL_DEVICE_CHECKLIST.md`](docs/PHASE5_REAL_DEVICE_CHECKLIST.md) — Physical device & hardware QA checklist
