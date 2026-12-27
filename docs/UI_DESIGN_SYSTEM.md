# UI Design System — Ultimate Global Edition

## Brand Aesthetic

- **Primary Theme (Black & Gold)**:
  - Canvas: `#0A0B0D`
  - Elevated Surface: `#121418`
  - Card Surface: `#161920`
  - Primary Gold Accent: `#D4AF37` (Soft Highlight: `#E5C663`)
  - Hairline Border: `#2A2F3A` / Gold Active Edge: `rgba(212, 175, 55, 0.42)`
  - Warm Ivory Text: `#F3EFE6` / Muted Slate: `#9B968B`
  - Status Tokens: Emerald (verified/online), Amber (warning/unverified/offline), Crimson (error/critical security)
- **Light & High-Contrast Support**: Android `Theme.kt` provides `DARK_GOLD`, `LIGHT`, `SYSTEM`, and High Contrast dark/light color schemes.

## Android App (Jetpack Compose + Material 3)

- Responsive shell switches from bottom `NavigationBar` (`< 700.dp`) to side `NavigationRail` (`>= 700.dp`).
- Full RTL/LTR support across English, Urdu, and Pashto via `CompositionLocalProvider(LocalLayoutDirection provides ...)`.
- Minimum `48.dp` interactive touch targets on chips, buttons, switches, and icon buttons.
- **Update Center** (`Settings → Updates`): installed version/build, source status, check button, severity chips (`Normal`, `Important`, `Critical Security`), progress bar, SHA-256 verification summary, explicit Install Update button, frequency controls, and release history.
- **Home Dashboard**: hero banner, KPI pills, non-intrusive update banner when a newer verified release or ready APK exists, quick shortcuts, favorites, automation scenes, and recent command lifecycle logs.

## Web Management Console (`web-dashboard/`)

- Persistent desktop left sidebar (`248px`) collapsing cleanly into a horizontal scrollable pill navigation bar on viewports `<= 900px`.
- Top KPI summary strip (`Devices`, `Rooms`, `Automations`, `Active Sessions`, `Protocol`).
- Accessible tablist semantics (`role="tablist"`, `aria-selected`, `aria-label`, `role="status"`, `:focus-visible` gold outline).
- Dedicated **Updates** view showing ecosystem version, CI/CD workflow summary, and Android verification status.
- Styled via `web-dashboard/src/styles.css` with zero browser storage persistence and zero raw HTML injection.
