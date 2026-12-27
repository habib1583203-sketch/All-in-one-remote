# Release & Versioning Guide

All four components share a single source of truth in `VERSION.json` (`protocolVersion: "1.0.0"`).

## Semantic Versioning

- **PATCH** (`1.0.0` → `1.0.1`): Bug fixes, security patches, small UI refinements.
- **MINOR** (`1.0.0` → `1.1.0`): Backward-compatible features and UI additions.
- **MAJOR** (`1.0.0` → `2.0.0`): Breaking protocol or schema changes.

Every bump also increments `androidVersionCode` and `companionVersionCode` monotonically so Android accepts upgrades safely.

## Bumping Versions Locally or via GitHub

Dry-run check:

```bash
node scripts/bump-version.mjs patch --dry-run
```

Apply bump:

```bash
node scripts/bump-version.mjs patch
```

Or run **GitHub → Actions → Version Bump** manually from desktop or mobile.

## Signed vs. Unsigned Fallback

- When `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`, and `KEY_ALIAS` are configured in GitHub Secrets, `release.yml` produces **signed** main-app APKs and publishes a **latest stable release** consumable by the in-app updater.
- When secrets are absent, `release.yml` never fakes signing: it uses an ephemeral Gradle init script to emit APKs explicitly named `*-UNSIGNED.apk`, marks the GitHub Release as a **prerelease**, and suppresses `make_latest`.
- Every release generates `SHA256SUMS.txt` and embeds a JSON metadata block:

```html
<!-- AIOR_UPDATE_META {"versionName":"1.0.1","androidVersionCode":2,"severity":"NORMAL","signed":true} -->
```

## Activating In-App Update Checks

After creating your official GitHub repository, set the `owner/repo` slug in:

- `VERSION.json` → `"githubRepository": "your-org/your-repo"`
- `app/src/main/res/values/strings.xml` → `<string name="github_update_repository" translatable="false">your-org/your-repo</string>`
