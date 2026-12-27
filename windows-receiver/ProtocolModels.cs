using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.Json.Serialization;

namespace AllInOneRemote.WindowsReceiver;

/// <summary>
/// Shared wire contract matching /shared-contracts/protocol-v1.schema.json (v1.0.0).
/// </summary>
public sealed record ProtocolEnvelope(
    [property: JsonPropertyName("protocolVersion")] string ProtocolVersion,
    [property: JsonPropertyName("messageId")] string MessageId,
    [property: JsonPropertyName("sessionId")] string SessionId,
    [property: JsonPropertyName("timestampUtc")] string TimestampUtc,
    [property: JsonPropertyName("senderId")] string SenderId,
    [property: JsonPropertyName("type")] string Type,
    [property: JsonPropertyName("payload")] JsonElement Payload,
    [property: JsonPropertyName("signature")] string Signature
);

public sealed record CommandPayload(
    [property: JsonPropertyName("commandId")] string CommandId,
    [property: JsonPropertyName("targetDeviceId")] string? TargetDeviceId,
    [property: JsonPropertyName("action")] string Action,
    [property: JsonPropertyName("parameters")] Dictionary<string, JsonElement>? Parameters,
    [property: JsonPropertyName("requiredScope")] string? RequiredScope,
    [property: JsonPropertyName("requiresConfirmation")] bool RequiresConfirmation,
    [property: JsonPropertyName("status")] string Status,
    [property: JsonPropertyName("errorCode")] string? ErrorCode,
    [property: JsonPropertyName("errorMessage")] string? ErrorMessage
);

public static class ProtocolCrypto
{
    public const string ProtocolVersion = "1.0.0";

    public static string ComputeHmacSha256Base64(string rawPayloadJson, string secretUtf8OrBase64)
    {
        var keyBytes = Encoding.UTF8.GetBytes(secretUtf8OrBase64);
        var dataBytes = Encoding.UTF8.GetBytes(rawPayloadJson);
        using var hmac = new HMACSHA256(keyBytes);
        return Convert.ToBase64String(hmac.ComputeHash(dataBytes));
    }

    /// <summary>
    /// Constant-time HMAC-SHA256 verification to prevent timing side-channel leaks.
    /// </summary>
    public static bool VerifyHmacSha256Base64(
        string rawPayloadJson,
        string secretUtf8OrBase64,
        string providedSignatureBase64)
    {
        if (string.IsNullOrWhiteSpace(secretUtf8OrBase64) || string.IsNullOrWhiteSpace(providedSignatureBase64))
            return false;

        var computed = Encoding.UTF8.GetBytes(ComputeHmacSha256Base64(rawPayloadJson, secretUtf8OrBase64));
        var provided = Encoding.UTF8.GetBytes(providedSignatureBase64);
        return CryptographicOperations.FixedTimeEquals(computed, provided);
    }

    public static string BuildSignedResponseJson(
        string sessionId,
        string hmacSecret,
        string messageType,
        CommandPayload payload)
    {
        var payloadJson = JsonSerializer.Serialize(payload);
        var signature = ComputeHmacSha256Base64(payloadJson, hmacSecret);
        var responseObj = new
        {
            protocolVersion = ProtocolVersion,
            messageId = Guid.NewGuid().ToString("D"),
            sessionId,
            timestampUtc = DateTimeOffset.UtcNow.ToString("yyyy-MM-ddTHH:mm:ssZ"),
            senderId = "windows_receiver",
            type = messageType,
            payload = JsonDocument.Parse(payloadJson).RootElement,
            signature
        };
        return JsonSerializer.Serialize(responseObj);
    }
}
