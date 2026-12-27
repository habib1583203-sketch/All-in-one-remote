# GitHub Actions CI/CD Automation

This repository includes zero-cost GitHub Actions workflows tailored for the four-component **ALL IN ONE REMOTE** ecosystem.

## Workflows Included

| Workflow File | Triggers | Jobs | Purpose |
| --- | --- | --- | --- |
| `.github/workflows/ci.yml` | Push, Pull Request, Manual | `android-main`, `android-companion`, `windows-receiver` (`windows-latest`), `web-dashboard`, `security-scan` | Compiles, tests, runs static security checks, and uploads artifacts. Uses minimum `contents: read` permission. |
| `.github/workflows/release.yml` | Tag push (`v*.*.*`), Manual dispatch | `build-android-release`, `build-windows-release`, `build-web-release`, `publish-github-release` | Builds signed APKs (or clearly-labeled `UNSIGNED` prereleases if signing secrets are absent), Windows x64 zip, Web Dashboard tarball, `SHA256SUMS.txt`, and publishes a GitHub Release with structured `AIOR_UPDATE_META` JSON. |
| `.github/workflows/version-bump.yml` | Manual dispatch (`patch`, `minor`, `major`) | `bump` | Runs `scripts/bump-version.mjs` to update `VERSION.json`, Android Gradle versions, and `web-dashboard/package.json` without overwriting existing tags. |
| `.github/dependabot.yml` | Weekly schedule | Dependabot | Checks updates for GitHub Actions, npm, Gradle, and NuGet dependencies. |

## Required Repository Secrets (For Signed Releases)

Configure these under **GitHub Repository → Settings → Secrets and variables → Actions**:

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
