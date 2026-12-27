# Windows PC Receiver (`windows-receiver/`)

## Status (Prompt 1 — Complete Development & Integration)
- **Source Status**: Implemented (`ProtocolModels.cs`, `ReceiverSessionHost.cs`, `WindowsInputAdapter.cs`, `TransportServer.cs`, `Program.cs`, and **6 xUnit tests** in `tests/ReceiverTests.cs`).
- **Compilation Status**: **NOT COMPILED in this cloud container** because the `.NET 8 SDK` (`dotnet`) is not installed in the Linux build environment.
- **Physical Testing Status**: **NOT tested on Windows 10/11**.

## Architecture & Security Safeguards
- Matches `/shared-contracts/protocol-v1.schema.json` (`1.0.0`).
- Rotating 6-digit single-use CSPRNG pairing PIN with 5-attempt lockout and interactive console `approve <pin> <peerName> <scopesCsv>`.
- Per-session 32-byte CSPRNG HMAC-SHA256 signing key verified using `CryptographicOperations.FixedTimeEquals`.
- Replay protection (`messageId` deduplication window), session expiration cleanup, authorized `DISCONNECT` handling, and strict scope checks (`view`, `media`, `volume`, `input`, `clipboard`, `file_transfer`, `power`).
- Guarded input handlers for media/presentation, navigation keys (`UP`, `DOWN`, `LEFT`, `RIGHT`, `OK`, `BACK`, `HOME`, `MENU`), bounded `KEYBOARD_TEXT` (<= 256 chars), bounded `MOUSE_PAD` deltas (±500 px), and consent-gated `CLIPBOARD_SYNC` (`userConsent=true`, <= 4096 chars).
- File-transfer inbox path confinement prevents directory traversal outside `Documents/AllInOneRemoteInbox`.
- Win32 `SendInput` and `LockWorkStation` calls are compiled strictly under `#if WINDOWS` with zero stealth/hidden services.

## Build & Run on Windows 10/11 (`.NET 8 SDK` required)
```powershell
dotnet test tests/WindowsReceiver.Tests.csproj
dotnet build WindowsReceiver.csproj -c Release
# Bind a TLS certificate before passing --serve for LAN connections:
# netsh http add sslcert ipport=0.0.0.0:8443 certhash=<THUMBPRINT> appid={<GUID>}
dotnet run --project WindowsReceiver.csproj -- --serve --listen=https://+:8443/v1/
```
