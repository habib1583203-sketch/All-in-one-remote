# In-App GitHub Releases Update System

Implemented in `app/src/main/java/com/example/update/AppUpdateManager.kt`, `UpdateModels.kt`, and `app/src/main/java/com/example/ui/screens/UpdateCenterScreen.kt`.

## Verification Chain (Zero Silent Installs)

1. **Repository validation**: Only valid `owner/repo` slugs are accepted. Default is empty (`""`) until configured so the app never points at an unverified or fake repository.
2. **HTTPS Official Endpoint**: Queries `https://api.github.com/repos/<owner>/<repo>/releases/latest`.
3. **Strict Asset & Redirect Filtering**: Only `https://github.com/<owner>/<repo>/releases/download/.../*.apk` assets are eligible. Redirects are permitted solely over HTTPS to `github.com`, `objects.githubusercontent.com`, or `release-assets.githubusercontent.com`.
4. **Asset Selection**: Prefers signed main-app APK releases over companion or `-UNSIGNED` artifacts.
5. **SHA-256 Integrity Verification**: Streams download to `cacheDir/updates/` (200 MB cap). If the release specifies a SHA-256 digest (via `AIOR_UPDATE_META` or release body), mismatches immediately delete the APK and surface an error.
6. **Package Identity & Version Check**: Confirms `archiveInfo.packageName == context.packageName` and archive `versionCode > installedVersionCode`.
7. **Signing Certificate Compatibility**: Verifies the downloaded APK signer SHA-256 matches the installed app (`GET_SIGNING_CERTIFICATES` on API 28+, `GET_SIGNATURES` on API 24–27). Unsigned or mismatched-key builds are deleted and rejected.
8. **Explicit User Approval**: Opens Android's official package installer via a non-exported `FileProvider` (`${applicationId}.updateprovider`, scoped strictly to `cacheDir/updates/`). On API 26+, prompts for `ACTION_MANAGE_UNKNOWN_APP_SOURCES` permission if not yet granted.

## Session Safety & Preferences

- Automatic checks respect the user's toggle (`autoUpdateEnabled`) and frequency (`Daily` / `Weekly` / `Manual Only`).
- Automatic checks and popups **never run or overlap active remote-control sessions** or sensitive confirmation dialogs.
- Check history (up to 12 entries) and last check timestamp are cached locally in `SharedPreferences("app_update_cache")`.

## Google Play Note

`REQUEST_INSTALL_PACKAGES` is intended for direct GitHub Releases distribution. If submitting a separate build to Google Play, remove the self-update installer permission and use Play In-App Updates instead.
