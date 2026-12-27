# Android Phone Companion (`android-companion/`)

## Status (Phase 2 Audit)
- **Source Status**: Standalone module implemented (`build.gradle.kts`, `AndroidManifest.xml`, `CompanionSessionManager.kt`, `CompanionProtocolClient.kt`, `CompanionScreenShareService.kt`, `CompanionActivity.kt`).
- **Compilation Status**: **NOT compiled inside the root Main App Gradle build** (intentionally kept separate so it does not affect the Main App preview). It requires opening/building as its own Android Gradle project with `settings.gradle.kts`.
- **Physical Device Testing Status**: **NOT tested on two physical Android devices**; `VirtualDisplay` + video encoding (MediaCodec/WebRTC) over a live LAN session remains pending physical QA.

## Security & OS Policy Guarantees
- Zero stealth flags, zero hidden background capture, zero accessibility bypasses.
- Screen sharing requires per-session Android `MediaProjectionManager.createScreenCaptureIntent()` user approval and runs inside a visible `mediaProjection` foreground service with a Stop button.
- File sharing uses Android Storage Access Framework (`OpenDocument`) zero-permission picker.
- Enforces single-use rotating PIN with 5-attempt lockout, constant-time HMAC-SHA256 verification, replay protection, and bounded 5–240 minute session expiration.
