# GitHub Actions CI/CD Automation

This repository includes zero-cost GitHub Actions workflows tailored for the four-component **ALL IN ONE REMOTE** ecosystem.

## Workflows Included

| Workflow File | Triggers | Jobs | Purpose |
| --- | --- | --- | --- |
| `.github/workflows/ci.yml` | Push, Pull Request, Manual | `android-main`, `android-companion`, `windows-receiver` (`windows-latest`), `web-dashboard`, `security-scan` | Compiles, tests, runs static security checks, and uploads artifacts. Uses minimum `contents: read` permission. |
| `.github/workflows/release.yml` | Tag push (`v*.*.*`), Manual dispatch | `build-android-release`, `build-windows-release`, `build-web-release`, `publish-github-release` | Builds signed APKs (or clearly-labeled `UNSIGNED` prereleases if signing secrets are absent), Windows x64 zip, Web Dashboard tarball, `SHA256SUMS.txt`, and publishes a GitHub Release with structured `AIOR_UPDATE_META` JSON. |
| `.github/workflows/version-bump.yml` | Manual dispatch (`patch`, `minor`, `major`) | `bump` | Runs `scripts/bump-version.mjs` to update `VERSION.json`, Android Gradle versions, and `web-dashboard/package.json` without overwriting existing tags. |
| `.github/dependabot.yml` | Weekly schedule | Dependabot | Checks updates for GitHub Actions, npm, Gradle, and NuGet dependencies. |

## Required Repository Secrets

Configure these under **GitHub Repository → Settings → Secrets and variables → Actions**:

### Firebase / Google Sign-In Configuration (Required for CI & Release)
- `GOOGLE_SERVICES_JSON_BASE64` — Base64-encoded content of the existing `app/google-services.json` belonging to Firebase project `gen-lang-client-0640735706` (package `com.aistudio.allinoneremote.qrxkmz`, containing Android OAuth client type `1` and Web OAuth client type `3` so `R.string.default_web_client_id` is generated).
  - Generate locally: `base64 -w 0 app/google-services.json` (Linux) or `base64 -i app/google-services.json | tr -d '\n'` (macOS).
  - Both `ci.yml` and `release.yml` also accept an already-tracked `app/google-services.json` (Option A). If restored from the secret, `scripts/validate-google-services.mjs` validates it without printing secrets and removes it in an `if: always()` cleanup step.
  - Because `debug.keystore` is gitignored, `ci.yml` generates an ephemeral CI-only debug keystore when absent so `:app:assembleDebug` succeeds; note that live Google Sign-In on a physical phone requires an APK signed with a keystore whose SHA-1 is registered in Firebase Console.

### Android Release Signing Secrets (Optional until publishing signed APKs)
- `KEYSTORE_BASE64` — Base64-encoded contents of your Android upload keystore (`.jks`)
- `STORE_PASSWORD` — Keystore password
- `KEY_PASSWORD` — Private key password
- `KEY_ALIAS` — Signing key alias (matches `upload` in `app/build.gradle.kts` when using the AI Studio release config)

> Never commit `.jks` keystores, passwords, or `.env` files to Git. Temporary keystores decoded during a release job are deleted in an `if: always()` cleanup step.

## Mobile-Only GitHub Workflow

1. Export or copy updated approved files from Google AI Studio.
2. Upload them via the GitHub mobile app or web UI to your repository's default branch.
3. GitHub Actions automatically runs `ci.yml` on every upload.
4. When ready to publish, trigger **Actions → Version Bump** (or push a `v1.x.y` tag) and then **Actions → Release**.
