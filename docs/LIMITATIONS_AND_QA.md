# ALL IN ONE REMOTE — Final Phase 10 QA & Release Matrix

> **Full release guide & operational documentation:** see `docs/FINAL_RELEASE_QA_REPORT.md`.

## 1. Release-Preparation Status
- **Status:** **Locally Release-Prepared (Debug APK, Unit/Robolectric/Node Regression, Lint & Metadata Verified)** — Pending user review, live hardware QA (`docs/PHASE5_REAL_DEVICE_CHECKLIST.md`), `.NET 8` Windows Receiver CI run, and supply of private upload keystore credentials for signed Release APK generation.
- **Protected Identity Preserved:** `applicationId = com.aistudio.allinoneremote.qrxkmz`, `namespace = com.example`, Firebase project `gen-lang-client-0640735706`, Firestore database `ai-studio-android-52e375e9-a832-44e8-9d36-43dcb0675cff`, `firestore.rules`, OAuth config, `debug.keystore` / `app/build.gradle.kts` signing blocks, Room DB v3, `.github/`, `windows-receiver/`, `web-dashboard/`, `shared-contracts/`.

## 2. Final Verification Summary Across Components

| Component | Status | Automated Checks | Scope & Boundaries |
|---|---|---|---|
| **Unified Android App (`:app`)** | **BUILT / TESTED** | `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` + `compile_applet` | **22 suites, 172 tests passed** (0 fail, 0 error, 0 skip); **0 Lint Errors**; single Debug APK signed with `debugConfig` |
| **Release APK (`:app:assembleRelease`)** | **NOT SIGNED HERE** | Release keystore env vars (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) & `my-upload-key.jks` absent in container | Preserved `app/build.gradle.kts` release signing block without inventing keys; supply real keystore in CI/local machine to emit signed release APK |
| **Web Dashboard (`web-dashboard/`)** | **SERVER VERIFIED / FRONTEND PENDING `npm ci`** | `node --test web-dashboard/server/server.test.mjs web-dashboard/server/contract.test.mjs web-dashboard/server/video.test.mjs` | **13 / 13 Node.js tests passed** (auth, lockout, CRUD, privacy, backup sanitize, AVSR v1 video relay encryption/replay). `node_modules` absent locally (`npm ci && npm run build` runs in CI) |
| **Windows PC Receiver (`windows-receiver/`)** | **PRESERVED / NOT COMPILED HERE** | `dotnet` SDK not installed in Linux container | Wire contract `protocol-v1.schema.json` + AVSR v1 framing aligned; `.NET 8` compilation and xUnit tests require Windows or `windows-latest` CI |
| **Firebase Config & Rules** | **CONFIG VERIFIED / LIVE TEST PENDING** | `node scripts/validate-google-services.mjs app/google-services.json` | `projectIdMatched=true`, `packageMatched=true`, `hasAndroidOAuth=true`, `hasWebOAuth=true`. Live Google Sign-In, App Check, and production Firestore require real GMS Android device |

## 3. Verified Android Debug APK Artifact

- **File:** `app/build/outputs/apk/debug/app-debug.apk`
- **Size:** `36,900,848` bytes
- **SHA-256:** `72ea87f26550ee32bca174c7d302c9c8e856d9366f56e898e08fc59c3dc7916`
- **Package / Version:** `com.aistudio.allinoneremote.qrxkmz`, `versionCode = 1`, `versionName = "1.0"`, `minSdk = 24`, `targetSdk = 37`
- **Signature Verification (`apksigner verify --verbose`):** `Verifies` via APK Signature Scheme **v2** (`1` signer, Android Debug test certificate)
- **Bundled Secret Scan:** Clean across `app/src/`, `windows-receiver/`, `web-dashboard/`, `shared-contracts/`, and `scripts/`.
