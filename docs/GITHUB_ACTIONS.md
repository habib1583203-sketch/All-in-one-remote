# GitHub Actions CI/CD Automation

This repository includes zero-cost GitHub Actions workflows tailored for the four-component **ALL IN ONE REMOTE** ecosystem (`habib1583203-sketch/All-in-one-remote`).

## Workflows Included

| Workflow File | Triggers | Jobs | Purpose |
| --- | --- | --- | --- |
| `.github/workflows/ci.yml` | Push (`main`, `master`, `develop`), Pull Request, Manual | `android-main`, `android-companion`, `windows-receiver` (`windows-latest`), `web-dashboard`, `security-scan` | Compiles, tests, runs Android Lint + static security checks, and uploads APKs and existing reports only. Uses minimum `contents: read` permission and Node 24–compatible action versions. |
| `.github/workflows/release.yml` | Tag push (`v*.*.*`), Manual dispatch | `build-android-release`, `build-windows-release`, `build-web-release`, `publish-github-release` | Uses `contents: read` by default (`contents: write` scoped strictly to `publish-github-release`). Builds signed APKs (or clearly-labeled `UNSIGNED` prereleases if signing secrets are absent), Windows x64 zip, Web Dashboard tarball, `SHA256SUMS.txt`, and publishes a GitHub Release with structured `AIOR_UPDATE_META` JSON. |
| `.github/workflows/version-bump.yml` | Manual dispatch (`patch`, `minor`, `major`) | `bump-version` | Runs `scripts/bump-version.mjs` to update `VERSION.json`, Android Gradle versions, and `web-dashboard/package.json` without overwriting existing tags. |
| `.github/dependabot.yml` | Weekly schedule | Dependabot | Checks updates for GitHub Actions, npm, Gradle, and NuGet dependencies. |

## Run #18 Fixes Applied

1. **Windows PC Receiver (`windows-receiver/WindowsReceiver.csproj`)**: Added `<Compile Remove="tests/**" />`, `<EmbeddedResource Remove="tests/**" />`, and `<None Remove="tests/**" />` so `WindowsReceiver.csproj` Release builds do not attempt to compile `tests/ReceiverTests.cs` without xUnit NuGet references, while `tests/WindowsReceiver.Tests.csproj` explicitly builds and runs the 6 xUnit tests into `tests/TestResults`.
2. **Android SDK Setup (`android-actions/setup-android@v4`)**: Upgraded from `@v3` (deprecated Node 20 runtime + legacy `tools` package default that failed Run #18) to `@v4` (Node 24 + `platform-tools`), and upgraded all workflow actions to maintained Node 24–compatible majors (`actions/checkout@v6`, `actions/setup-java@v5`, `gradle/actions/setup-gradle@v6`, `actions/setup-dotnet@v5`, `actions/setup-node@v6`, `actions/upload-artifact@v6`, `actions/download-artifact@v7`).
3. **Android Lint (`MissingTranslation`)**: Added Urdu (`values-ur/strings.xml`) and Pashto (`values-ps/strings.xml`) translations for all 6 Software Updates strings so `:app:lintDebug` and `:app:lint` pass with 0 errors.
4. **Conditional Report Uploads**: Added `if: always()` report-existence checks in `android-main`, `android-companion`, and `windows-receiver` so test/lint reports upload whenever generated (including after test failures) without masking job failures or emitting `No files were found` warnings.

## Required Repository Secrets

Configure these under **GitHub Repository → Settings → Secrets and variables → Actions**:

### Firebase / Google Sign-In Configuration (Required for CI & Release)
- `GOOGLE_SERVICES_JSON_BASE64` — Base64-encoded content of the existing `app/google-services.json` belonging to Firebase project `gen-lang-client-0640735706` (package `com.aistudio.allinoneremote.qrxkmz`, containing Android OAuth client type `1` and Web OAuth client type `3` so `R.string.default_web_client_id` is generated).
  - Generate locally: `base64 -w 0 app/google-services.json` (Linux) or `base64 -i app/google-services.json | tr -d '\n'` (macOS).
  - Both `ci.yml` and `release.yml` also accept an already-tracked `app/google-services.json`. If restored from the secret, `scripts/validate-google-services.mjs` validates it without printing secrets and removes it in an `if: always()` cleanup step.
  - Because `debug.keystore` is gitignored, `ci.yml` generates an ephemeral CI-only debug keystore when absent so `:app:assembleDebug` succeeds; live Google Sign-In on a physical phone still requires an APK signed with a keystore whose SHA-1 is registered in Firebase Console.

### Android Release Signing Secrets (Optional until publishing signed APKs)
- `KEYSTORE_BASE64` — Base64-encoded contents of your Android upload keystore (`.jks`)
- `STORE_PASSWORD` — Keystore password
- `KEY_PASSWORD` — Private key password
- `KEY_ALIAS` — Signing key alias (matches `upload` in `app/build.gradle.kts` when using the AI Studio release config)

> Never commit `.jks` keystores, passwords, or `.env` files to Git. Temporary keystores decoded during a release job are deleted in an `if: always()` cleanup step.
