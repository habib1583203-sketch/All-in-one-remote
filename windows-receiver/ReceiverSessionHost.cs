using System.Collections.Concurrent;
using System.Security.Cryptography;
using System.Text.Json;

namespace AllInOneRemote.WindowsReceiver;

public sealed record ActiveSession(
    string SessionId,
    string PeerName,
    HashSet<string> ApprovedScopes,
    bool IsTrusted,
    DateTimeOffset ExpiresAtUtc,
    string HmacSecretBase64
);

/// <summary>
/// Consent-first Windows PC Receiver session authority.
/// - Single-use rotating 6-digit PIN with short expiry
/// - Per-session CSPRNG HMAC signing key
/// - Constant-time signature verification and messageId replay protection
/// - Strict scope enforcement and instant owner disconnect controls
/// </summary>
public sealed class ReceiverSessionHost
{
    private readonly ConcurrentDictionary<string, ActiveSession> _sessions = new();
    private readonly ConcurrentDictionary<string, DateTimeOffset> _seenMessageIds = new();
    private readonly List<string> _activityLog = new();
    private readonly object _logLock = new();
    private string? _pendingPin;
    private DateTimeOffset _pinExpiresUtc = DateTimeOffset.MinValue;
    private int _failedPinAttempts;
    private const int MaxPinAttempts = 5;

    public string GeneratePairingPin(TimeSpan ttl)
    {
        var pin = RandomNumberGenerator.GetInt32(100_000, 1_000_000).ToString();
        _pendingPin = pin;
        _pinExpiresUtc = DateTimeOffset.UtcNow.Add(ttl);
        _failedPinAttempts = 0;
        Log($"Generated single-use pairing PIN (expires {_pinExpiresUtc:O}).");
        return pin;
    }

    public ActiveSession? ApprovePairing(
        string submittedPin,
        string peerName,
        IEnumerable<string> ownerApprovedScopes,
        bool trustDevice,
        TimeSpan sessionDuration)
    {
        if (_pendingPin is null || DateTimeOffset.UtcNow > _pinExpiresUtc)
        {
            Log($"Rejected expired/absent pairing attempt from {peerName}.");
            return null;
        }

        var pinMatch = CryptographicOperations.FixedTimeEquals(
            System.Text.Encoding.UTF8.GetBytes(submittedPin.Trim()),
            System.Text.Encoding.UTF8.GetBytes(_pendingPin));

        if (!pinMatch)
        {
            _failedPinAttempts++;
            Log($"Rejected invalid pairing PIN attempt #{_failedPinAttempts} from {peerName}.");
            if (_failedPinAttempts >= MaxPinAttempts)
            {
                _pendingPin = null;
                Log("Pairing PIN invalidated after repeated failed attempts.");
            }
            return null;
        }

        _pendingPin = null;
        _failedPinAttempts = 0;

        var scopes = new HashSet<string>(
            ownerApprovedScopes.Where(s => !string.IsNullOrWhiteSpace(s)).Select(s => s.Trim().ToLowerInvariant()),
            StringComparer.OrdinalIgnoreCase);

        var session = new ActiveSession(
            SessionId: Guid.NewGuid().ToString("D"),
            PeerName: string.IsNullOrWhiteSpace(peerName) ? "Authorized Peer" : peerName.Trim(),
            ApprovedScopes: scopes,
            IsTrusted: trustDevice,
            ExpiresAtUtc: DateTimeOffset.UtcNow.Add(sessionDuration),
            HmacSecretBase64: Convert.ToBase64String(RandomNumberGenerator.GetBytes(32))
        );

        _sessions[session.SessionId] = session;
        Log($"Session APPROVED for {session.PeerName} (scopes=[{string.Join(",", session.ApprovedScopes)}], trusted={trustDevice}).");
        return session;
    }

    public (bool Allowed, string Status, string Detail, ActiveSession? Session) VerifyAndAuthorizeEnvelope(
        ProtocolEnvelope envelope)
    {
        CleanupExpired();

        if (envelope.ProtocolVersion != ProtocolCrypto.ProtocolVersion)
            return (false, "ACTION_FAILED", "Unsupported protocol version.", null);

        if (string.IsNullOrWhiteSpace(envelope.SessionId) || !_sessions.TryGetValue(envelope.SessionId, out var session))
            return (false, "ACTION_FAILED", "Session not found or disconnected.", null);

        if (DateTimeOffset.UtcNow > session.ExpiresAtUtc)
        {
            _sessions.TryRemove(envelope.SessionId, out _);
            Log($"Expired session removed: {session.PeerName}");
            return (false, "ACTION_FAILED", "Session expired. Re-pair required.", null);
        }

        var rawPayloadJson = envelope.Payload.GetRawText();
        if (!ProtocolCrypto.VerifyHmacSha256Base64(rawPayloadJson, session.HmacSecretBase64, envelope.Signature))
        {
            Log($"SECURITY: Rejected invalid HMAC signature for session {session.PeerName}.");
            // Never return Session on failed HMAC to prevent signing-oracle replies in TransportServer.
            return (false, "ACTION_FAILED", "Invalid message signature.", null);
        }

        if (string.IsNullOrWhiteSpace(envelope.MessageId) ||
            !_seenMessageIds.TryAdd(envelope.MessageId, DateTimeOffset.UtcNow.AddMinutes(5)))
        {
            Log($"SECURITY: Rejected replayed messageId from {session.PeerName}.");
            // Never sign replay errors with the active session secret.
            return (false, "ACTION_FAILED", "Duplicate or missing messageId.", null);
        }

        CommandPayload? cmd;
        try
        {
            cmd = envelope.Payload.Deserialize<CommandPayload>();
        }
        catch (JsonException)
        {
            return (false, "ACTION_FAILED", "Malformed command payload.", session);
        }

        if (cmd is null || string.IsNullOrWhiteSpace(cmd.Action))
            return (false, "ACTION_FAILED", "Missing command action.", session);

        if (string.Equals(cmd.Action, "DISCONNECT", StringComparison.OrdinalIgnoreCase))
        {
            Disconnect(session.SessionId);
            return (true, "ACTION_CONFIRMED", "Session disconnected.", session);
        }

        var requiredScope = (cmd.RequiredScope ?? "view").Trim().ToLowerInvariant();
        if (!session.ApprovedScopes.Contains(requiredScope))
        {
            Log($"Blocked '{cmd.Action}' from {session.PeerName}: missing scope '{requiredScope}'.");
            return (false, "ACTION_FAILED", $"Owner did not grant scope '{requiredScope}'.", session);
        }

        Log($"Authorized '{cmd.Action}' from {session.PeerName} (scope={requiredScope}).");
        return (true, "ACKNOWLEDGED", $"Authorized '{cmd.Action}'.", session);
    }

    public IReadOnlyList<ActiveSession> ListActiveSessions()
    {
        CleanupExpired();
        return _sessions.Values.ToList();
    }

    public void Disconnect(string sessionId)
    {
        if (_sessions.TryRemove(sessionId, out var removed))
            Log($"Session disconnected: {removed.PeerName}");
    }

    public void DisconnectAll()
    {
        _sessions.Clear();
        _seenMessageIds.Clear();
        _pendingPin = null;
        Log("ALL remote sessions disconnected and PIN invalidated.");
    }

    public IReadOnlyList<string> GetActivityLog()
    {
        lock (_logLock)
        {
            return _activityLog.ToList().AsReadOnly();
        }
    }

    private void CleanupExpired()
    {
        var now = DateTimeOffset.UtcNow;
        foreach (var kv in _sessions)
        {
            if (now > kv.Value.ExpiresAtUtc)
                _sessions.TryRemove(kv.Key, out _);
        }
        foreach (var kv in _seenMessageIds)
        {
            if (now > kv.Value)
                _seenMessageIds.TryRemove(kv.Key, out _);
        }
    }

    private void Log(string entry)
    {
        var line = $"[{DateTimeOffset.UtcNow:yyyy-MM-dd HH:mm:ss}Z] {entry}";
        lock (_logLock)
        {
            _activityLog.Add(line);
            if (_activityLog.Count > 500) _activityLog.RemoveAt(0);
        }
        Console.WriteLine(line);
    }
}
