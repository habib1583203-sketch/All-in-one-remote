# Phase 5 — Real Device & Windows Host QA Runbook

Use this checklist on real target hardware (Windows 10/11 PC + two Android phones + IR/Wi-Fi/BT appliances) to close the items that cannot execute inside a headless Linux cloud build container.

## 1. Windows PC Receiver (Windows 10/11 with .NET 8 SDK)
```powershell
cd windows-receiver
dotnet --version                      # Expect 8.0.x
dotnet test tests/WindowsReceiver.Tests.csproj
dotnet build WindowsReceiver.csproj -c Release
```
- Expected xUnit tests (**6 total**): `PinLockoutRejectsAfterFiveFailedAttempts`, `EnvelopeVerificationChecksSignatureReplayAndScope`, `FileInboxPathRejectsTraversal`, `UnsupportedProtocolVersionAndAuthorizedDisconnectAreHandled`, `ExpiredSessionIsRejectedAndRemoved`, `InputAdapterValidatesNavKeysBoundsAndClipboardConsent`.
- Bind an OS-trusted TLS certificate on Windows before LAN exposure:
  ```powershell
  netsh http add sslcert ipport=0.0.0.0:8443 certhash=<CERT_THUMBPRINT> appid="{00000000-0000-0000-0000-000000000000}"
  dotnet run --project WindowsReceiver.csproj -- --serve --listen=https://+:8443/v1/
  ```
- Verify live WSS connection from Android Main App:
  - Test single-use PIN pairing & 5-attempt lockout.
  - Test `VOL_UP`, `VOL_DOWN`, `MUTE`, `PLAY_PAUSE`, `NEXT`, `PREV`, `SLIDE_NEXT`, `SLIDE_PREV`, `LOCK_PC`, `FILE_SEND` (verify inbox confinement).
  - Verify `DISCONNECT` terminates the session cleanly and returns `COMMAND_ACK` / `ACTION_CONFIRMED`.
- Known Windows-specific limitation: `WindowsInputAdapter.cs` uses Win32 `SendInput` / `LockWorkStation`, which only executes inside an interactive unlocked desktop session (`#if WINDOWS`). Running as a Session 0 service cannot inject desktop input.

## 2. Android Physical Device QA (Main App + Companion)
- **Google Sign-In & Firestore Sync (Main App)**:
  1. Install debug APK (`com.aistudio.allinoneremote.qrxkmz`, signed with matching SHA-1 `13:C0:5A:44:D9:C8:41:5A:BC:47:7A:A9:C4:DD:BA:9A:B1:4D:21:77`).
  2. Open **Settings → Cloud Sync & Google Account → Sign in with Google**.
  3. Confirm local devices remain usable while signed out.
  4. Push local devices/groups/automations/preferences → verify docs appear ONLY under `/apps/all_in_one_remote/users/{uid}/...` in database `ai-studio-android-52e375e9-a832-44e8-9d36-43dcb0675cff`.
  5. Toggle Airplane Mode, edit a device favorite, confirm queued count increments in `pending_sync_ops`, reconnect, tap **Flush Offline Queue**.
  6. Test second device modifying the same record and verify `CONFLICT_REMOTE_WINS` appears in **Recent Sync Audit**.
  7. Test **Delete Cloud Account & Data** (re-auth prompt → cloud data deleted → local Room devices preserved).
- **Two-Phone Android Companion QA**:
  1. Install `android-companion-debug.apk` (`com.aistudio.allinoneremote.companion`) on Phone B.
  2. Rotate PIN, select scopes, approve local session, enter controller `host:port`, tap **Connect WSS Session**.
  3. Confirm **Share Screen** always prompts Android `MediaProjection` consent and displays the persistent foreground notification (`Stop` button ends immediately).
  4. Note: `VirtualDisplay` + video frame encoder/streaming transport still needs physical two-phone QA.

## 3. Real Remote Hardware QA
- **Wi-Fi / mDNS / SSDP**: Connect phone & appliance/receiver to the same non-isolated LAN. Grant `NEARBY_WIFI_DEVICES` (API 33+). Confirm `MulticastLock` resolves `_allinoneremote._tcp.` and SSDP `239.255.255.250:1900` responders.
- **Bluetooth / BLE**: Grant `BLUETOOTH_SCAN` and `BLUETOOTH_CONNECT` (API 31+). Confirm OS-bonded list and BLE advertiser scan.
- **Infrared (38kHz)**: On a phone with a built-in IR blaster, verify `ConsumerIrManager.hasIrEmitter() == true` and test physical TV/AC reception (note: NEC code bytes per brand/model still require brand-specific hex/code tables for universal physical compatibility).

## 4. Web Dashboard Secure Firebase Cloud Sync Assessment (Design Only — Not Activated)
- Current state: `web-dashboard/` uses a local-only `127.0.0.1`-bound Node API (`scrypt` + Bearer token in memory + 5-attempt lockout + CSP + strict CORS allowlist + zero public control routes).
- Recommended optional upgrade path (preserving Spark free tier & zero public access):
  1. Add Firebase Web SDK (`firebase/auth` + `firebase/firestore`) configured with project `gen-lang-client-0640735706` and **explicit named database** `ai-studio-android-52e375e9-a832-44e8-9d36-43dcb0675cff`.
  2. Add only the local/approved dashboard origin to Firebase Auth **Authorized domains** (do not enable anonymous or password auth).
  3. Reuse the exact `/apps/all_in_one_remote/users/{userId}` paths and existing deployed `firestore.rules` — **zero rule weakening, zero public endpoints, zero Blaze billing**.
  4. Keep local API tokens in React memory only (never `localStorage`/`sessionStorage`), and never write pairing PINs or `hmacSecretBase64` from the web dashboard.
