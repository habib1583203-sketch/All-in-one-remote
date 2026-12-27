# Security Architecture & Audit Summary

## Ecosystem Security Controls

| Layer | Implemented Safeguards |
| --- | --- |
| **Shared Protocol (`v1.0.0`)** | HMAC-SHA256 signed envelopes over canonical JSON slice, nonce replay cache (bounded), explicit expiration, strict depth-1 JSON field extraction, host:port validation. |
| **Android Main App** | Owner-isolated Firestore rules (`gen-lang-client-0640735706`), Google Sign-In via Credential Manager, App Check (`DebugAppCheckProviderFactory` strictly in `BuildConfig.DEBUG`, `RecaptchaAppCheckProviderFactory` in release), two-step confirmation for sensitive actions, `usesCleartextTraffic="false"`, `allowBackup="false"`, zero hardcoded API keys. |
| **Android In-App Updater** | HTTPS-only official GitHub Releases URL & redirect allowlist, SHA-256 verification with immediate delete on mismatch, package ID + monotonic `versionCode` + signing cert SHA-256 check, non-exported scoped `FileProvider`, explicit user install approval. |
| **Android Phone Companion** | Canonical HMAC slice alignment, bounded replay cache, strict host:port validation, explicit MediaProjection user consent. |
| **Windows PC Receiver** | Fail-closed HMAC session check (returns `null` session on invalid HMAC/blank ID/replay), bounded keyboard (`<= 256`) & mouse (`±500`) inputs, consent-gated clipboard (`userConsent=true`, `<= 4096`). |
| **Web Management Console** | Bound to `127.0.0.1`, first-run scrypt passcode (`>= 8` chars), lockout after 5 failed logins, Bearer tokens strictly in React memory (never `localStorage`/`sessionStorage`), strict CSP & CORS allowlist (no wildcard), rejects non-object JSON bodies with HTTP `400`, zero `dangerouslySetInnerHTML`/`innerHTML`/`eval`. |
| **CI/CD Pipelines** | Least-privilege workflow permissions (`contents: read` on CI), keystore decoded only in `RUNNER_TEMP` and deleted in `if: always()`, unsigned fallback clearly labeled `UNSIGNED` + `prerelease: true`, Dependabot enabled. |

## Verification Status (Static Checks)

- `STATIC_SECRET_GREP_CLEAN` across `app/src/main/`, `android-companion/src/main/`, `web-dashboard/src/`, `web-dashboard/server/`, `.github/`, and `scripts/`.
- `WEB_SECURITY_GREP_CLEAN` (no `localStorage`, `sessionStorage`, `dangerouslySetInnerHTML`, `innerHTML`, `outerHTML`, `eval(`, `new Function`).
- Firestore Emulator owner-isolation test suite: **4/4 passed**.
- Note: Physical-device testing, production signing key verification, and Windows `.NET 8` runtime execution remain documented as `NOT TESTED` / `BLOCKED` in `docs/LIMITATIONS_AND_QA.md`.
