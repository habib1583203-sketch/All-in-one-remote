# Web Management Dashboard (`web-dashboard/`)

## Status (Phase 2 Audit)
- **Backend API (`server/index.mjs`)**: Zero-dependency Node.js HTTP server **executed and verified** via `node --test server/server.test.mjs`.
- **Frontend (`src/App.tsx`)**: Upgraded React + TypeScript management console connected to `/api/*` with Bearer tokens stored in memory only (no `localStorage`/`sessionStorage`). `node_modules` are not pre-installed in this container, so Vite/TypeScript bundling has NOT been run here unless `npm install` is executed.
- **Cloud Sync**: **NOT provisioned** (Firebase Firestore and Google Sign-In are not yet enabled in this project). Current API persists dashboard state in memory for local management.

## Security Safeguards
- No hardcoded admin passcodes or secrets. First-run setup (`POST /api/auth/setup`) claims an owner passcode (8+ chars) hashed with `scrypt` + CSPRNG salt, or pass `ADMIN_PASSCODE` via environment variable.
- Opaque 32-byte CSPRNG Bearer tokens with 1-hour expiry and immediate revocation via `Disconnect All`.
- Rate limiting / 60s lockout after 5 failed login attempts.
- Strict CORS allowlist (never wildcard `*`), CSP, `nosniff`, `DENY` framing, and `no-store` cache headers.
- Default bind host is `127.0.0.1` (local-only).

## Local Commands
```bash
npm run test:server   # Runs automated API security & CRUD tests (Node 22+)
npm run start:server  # Starts API on http://127.0.0.1:8787
npm install && npm run dev   # Optional frontend dev server on http://localhost:5173
```
