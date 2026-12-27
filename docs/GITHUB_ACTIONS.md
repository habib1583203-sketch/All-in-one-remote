# GitHub Actions CI/CD Automation

This repository includes zero-cost GitHub Actions workflows tailored for the consolidated **ALL IN ONE REMOTE** ecosystem (`habib1583203-sketch/All-in-one-remote`), producing **one unified Android APK** (`:app`) alongside standalone Windows PC Receiver (`windows-receiver/`) and Web Dashboard (`web-dashboard/`) artifacts.

## Workflows Included

| Workflow File | Triggers | Jobs | Purpose |
| --- | --- | --- | --- |
| `.github/workflows/ci.yml` | Push (`main`, `master`, `develop`), Pull Request, Manual | `android-main`, `windows-receiver` (`windows-latest`), `web-dashboard`, `security-scan` | Compiles, tests, runs Android Lint + static security checks, enforces strictly **1** Android APK (`android-unified-debug-apk`), and uploads existing reports only. Uses minimum `contents: read` permission and Node 24–compatible action versions. |
| `.github/workflows/release.yml` | Tag push (`v*.*.*`), Manual dispatch | `build-android-release`, `build-windows-release`, `build-web-release`, `publish-github-release` | Uses `contents: read` by default (`contents: write` scoped strictly to `publish-github-release`). Builds one signed unified Android APK (or clearly-labeled `UNSIGNED` prerelease if signing secrets are absent), Windows x64 zip, Web Dashboard tarball, `SHA256SUMS.txt`, and publishes a GitHub Release with structured `AIOR_UPDATE_META` JSON. |
| `.github/workflows/version-bump.yml` | Manual dispatch (`patch`, `minor`, `major`) | `bump-version` | Runs `scripts/bump-version.mjs` to update `VERSION.json`, `app/build.gradle.kts`, and `web-dashboard/package.json` without overwriting existing tags. |
| `.github/dependabot.yml` | Weekly schedule | Dependabot | Checks updates for GitHub Actions, npm, Gradle, and NuGet dependencies. |

## Run #20, Run #27 & Consolidation Fixes Applied

1. **Run #27 Robolectric `MavenArtifactFetcher` Fix (`app/build.gradle.kts`, `AppUpdateManager`, tests)**: On fresh CI runners (`~/.m2/repository` empty), `RobolectricTestRunner` (`AllInOneEngineTest`) triggered `MavenArtifactFetcher.java:129` (`HttpURLConnection` without timeouts/retries) to download 213 MB `org.robolectric:android-all-instrumented:16-robolectric-13921718-i7` from Maven Central during JUnit execution. Added a `robolectricSdk` Gradle configuration + `PrepareRobolectricDepsTask` that resolves the SDK via Gradle's cached dependency engine (`setup-gradle@v6`), writes `build/generated/robolectric/robolectric-deps.properties`, and injects `-Drobolectric-deps.properties=...` into all `Test` tasks so `LegacyDependencyResolver` resolves the SDK completely offline (`--offline` verified). Pinned `@Config(sdk = [36])` across all Robolectric test classes and added deterministic local `HttpServer` fixture tests for timeouts, HTTP 503, malformed JSON, checksum mismatch, and successful download.
2. **Gradle Settings Foojay Failure (`settings.gradle.kts`)**: Verified zero `java { toolchain }` blocks exist anywhere in Gradle scripts (`setup-java@v5` supplies JDK 21 and Android modules use `JavaVersion.VERSION_11`). Removed `plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }` to eliminate the Run #20 plugin resolution error.
3. **Single-APK Consolidation**: Merged Android Phone Companion (`CompanionSessionManager`, `CompanionProtocolClient`, `CompanionScreenShareService`, `CompanionSessionManagerTest`, and `EcosystemHubTab`) directly into `:app` (`com.aistudio.allinoneremote.qrxkmz`), removed the standalone `:android-companion` module, and added an explicit `APK_COUNT -ne 1` verification guard in `ci.yml`.
4. **Run #18 Carryover Fixes Preserved**: Maintained `<Compile Remove="tests/**" />` / `<EmbeddedResource Remove="tests/**" />` / `<None Remove="tests/**" />` in `windows-receiver/WindowsReceiver.csproj`, Node 24–native actions (`actions/checkout@v6`, `actions/setup-java@v5`, `android-actions/setup-android@v4`, `gradle/actions/setup-gradle@v6`, `actions/setup-dotnet@v5`, `actions/setup-node@v6`, `actions/upload-artifact@v6`, `actions/download-artifact@v7`), full `values-ur`/`values-ps` translations (`0` MissingTranslation errors), and `if: always()` report-existence checks.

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
