using System.Text.Json;
using AllInOneRemote.WindowsReceiver;
using Xunit;

namespace AllInOneRemote.WindowsReceiver.Tests;

public sealed class ReceiverTests
{
    [Fact]
    public void PinLockoutRejectsAfterFiveFailedAttempts()
    {
        var host = new ReceiverSessionHost();
        var pin = host.GeneratePairingPin(TimeSpan.FromMinutes(2));
        var wrong = pin == "123456" ? "654321" : "123456";

        for (int i = 0; i < 5; i++)
            Assert.Null(host.ApprovePairing(wrong, "Attacker", new[] { "media" }, false, TimeSpan.FromMinutes(10)));

        // Valid PIN must now be invalidated
        Assert.Null(host.ApprovePairing(pin, "Owner", new[] { "media" }, false, TimeSpan.FromMinutes(10)));
    }

    [Fact]
    public void EnvelopeVerificationChecksSignatureReplayAndScope()
    {
        var host = new ReceiverSessionHost();
        var pin = host.GeneratePairingPin(TimeSpan.FromMinutes(2));
        var session = host.ApprovePairing(pin, "Pixel Phone", new[] { "media" }, false, TimeSpan.FromMinutes(30));
        Assert.NotNull(session);

        var payloadJson = JsonSerializer.Serialize(new
        {
            commandId = "cmd-1",
            targetDeviceId = "pc-1",
            action = "PLAY_PAUSE",
            parameters = new { },
            requiredScope = "media",
            requiresConfirmation = false,
            status = "SUBMITTED",
            errorCode = (string?)null,
            errorMessage = (string?)null
        });
        var sig = ProtocolCrypto.ComputeHmacSha256Base64(payloadJson, session!.HmacSecretBase64);
        var env = new ProtocolEnvelope(
            ProtocolCrypto.ProtocolVersion,
            "msg-001",
            session.SessionId,
            DateTimeOffset.UtcNow.ToString("O"),
            "android_main",
            "COMMAND_REQUEST",
            JsonDocument.Parse(payloadJson).RootElement,
            sig
        );

        var first = host.VerifyAndAuthorizeEnvelope(env);
        Assert.True(first.Allowed);

        // Tampered signature must fail and must NOT expose Session for signed error replies
        var forged = env with { MessageId = "msg-forged", Signature = "AAAA" };
        var forgedRes = host.VerifyAndAuthorizeEnvelope(forged);
        Assert.False(forgedRes.Allowed);
        Assert.Null(forgedRes.Session);

        // Replay must fail and must NOT return Session
        var replay = host.VerifyAndAuthorizeEnvelope(env);
        Assert.False(replay.Allowed);
        Assert.Null(replay.Session);

        // Missing scope on an authenticated message fails but returns Session for signed ERROR ack
        var powerPayload = payloadJson.Replace("\"media\"", "\"power\"");
        var powerEnv = env with
        {
            MessageId = "msg-002",
            Payload = JsonDocument.Parse(powerPayload).RootElement,
            Signature = ProtocolCrypto.ComputeHmacSha256Base64(powerPayload, session.HmacSecretBase64)
        };
        var denied = host.VerifyAndAuthorizeEnvelope(powerEnv);
        Assert.False(denied.Allowed);
        Assert.NotNull(denied.Session);
    }

    [Fact]
    public void FileInboxPathRejectsTraversal()
    {
        var adapter = new WindowsInputAdapter(Path.Combine(Path.GetTempPath(), "aior_inbox_test"));
        var safe = adapter.ResolveSafeInboxPath("../../etc/passwd");
        Assert.Equal("passwd", Path.GetFileName(safe));
        Assert.Contains("aior_inbox_test", safe);
    }

    [Fact]
    public void UnsupportedProtocolVersionAndAuthorizedDisconnectAreHandled()
    {
        var host = new ReceiverSessionHost();
        var pin = host.GeneratePairingPin(TimeSpan.FromMinutes(2));
        var session = host.ApprovePairing(pin, "Pixel Phone", new[] { "view" }, false, TimeSpan.FromMinutes(10));
        Assert.NotNull(session);

        var payloadJson = JsonSerializer.Serialize(new
        {
            commandId = "cmd-dc-1",
            targetDeviceId = "pc-1",
            action = "DISCONNECT",
            parameters = new { },
            requiredScope = "view",
            requiresConfirmation = false,
            status = "SUBMITTED",
            errorCode = (string?)null,
            errorMessage = (string?)null
        });
        var sig = ProtocolCrypto.ComputeHmacSha256Base64(payloadJson, session!.HmacSecretBase64);

        var wrongVersionEnv = new ProtocolEnvelope(
            "2.0.0", "msg-v2", session.SessionId, DateTimeOffset.UtcNow.ToString("O"),
            "android_main", "COMMAND_REQUEST", JsonDocument.Parse(payloadJson).RootElement, sig);
        Assert.False(host.VerifyAndAuthorizeEnvelope(wrongVersionEnv).Allowed);

        var dcEnv = wrongVersionEnv with { ProtocolVersion = ProtocolCrypto.ProtocolVersion, MessageId = "msg-dc" };
        var res = host.VerifyAndAuthorizeEnvelope(dcEnv);
        Assert.True(res.Allowed);
        Assert.Equal("ACTION_CONFIRMED", res.Status);
        Assert.Empty(host.ListActiveSessions());
    }

    [Fact]
    public void ExpiredSessionIsRejectedAndRemoved()
    {
        var host = new ReceiverSessionHost();
        var pin = host.GeneratePairingPin(TimeSpan.FromMinutes(2));
        var session = host.ApprovePairing(pin, "Temp Phone", new[] { "view" }, false, TimeSpan.Zero);
        Assert.NotNull(session);
        Thread.Sleep(20);
        Assert.Empty(host.ListActiveSessions());
    }

    [Fact]
    public void InputAdapterValidatesNavKeysBoundsAndClipboardConsent()
    {
        var adapter = new WindowsInputAdapter(Path.Combine(Path.GetTempPath(), "aior_inbox_test2"));

        var nav = adapter.Execute(new CommandPayload("c1", "pc-1", "UP", null, "input", false, "SUBMITTED", null, null));
        Assert.True(nav.Success);

        var okText = adapter.Execute(new CommandPayload(
            "c2", "pc-1", "KEYBOARD_TEXT",
            new Dictionary<string, JsonElement> { ["value"] = JsonDocument.Parse("\"Hello\"").RootElement },
            "input", false, "SUBMITTED", null, null));
        Assert.True(okText.Success);

        var hugeText = new string('a', 300);
        var badText = adapter.Execute(new CommandPayload(
            "c3", "pc-1", "KEYBOARD_TEXT",
            new Dictionary<string, JsonElement> { ["value"] = JsonDocument.Parse($"\"{hugeText}\"").RootElement },
            "input", false, "SUBMITTED", null, null));
        Assert.False(badText.Success);

        var badMouse = adapter.Execute(new CommandPayload(
            "c4", "pc-1", "MOUSE_PAD",
            new Dictionary<string, JsonElement>
            {
                ["dx"] = JsonDocument.Parse("999").RootElement,
                ["dy"] = JsonDocument.Parse("0").RootElement
            },
            "input", false, "SUBMITTED", null, null));
        Assert.False(badMouse.Success);

        var noConsentClip = adapter.Execute(new CommandPayload(
            "c5", "pc-1", "CLIPBOARD_SYNC",
            new Dictionary<string, JsonElement> { ["value"] = JsonDocument.Parse("\"copy\"").RootElement },
            "clipboard", false, "SUBMITTED", null, null));
        Assert.False(noConsentClip.Success);

        var consentClip = adapter.Execute(new CommandPayload(
            "c6", "pc-1", "CLIPBOARD_SYNC",
            new Dictionary<string, JsonElement>
            {
                ["value"] = JsonDocument.Parse("\"copy\"").RootElement,
                ["userConsent"] = JsonDocument.Parse("true").RootElement
            },
            "clipboard", false, "SUBMITTED", null, null));
        Assert.True(consentClip.Success);
    }

    [Fact]
    public void VideoFrameProtocolRoundTripAndSecurityChecks()
    {
        var key = VideoFrameProtocol.DeriveSessionVideoKey("sess-win-1", "base64-secret-example");
        var prefix = new byte[] { 0x11, 0x22, 0x33, 0x44 };
        var payload = new byte[] { 0x00, 0x00, 0x00, 0x01, 0x67, 0x42, 0xE0, 0x1E };

        var packet = VideoFrameProtocol.EncodeEncryptedFrame(
            key, prefix, 1UL, 1000L, 1280, 720, true, false, false, payload);

        var ok = VideoFrameProtocol.DecodeAndVerifyFrame(packet, key, 0UL);
        Assert.True(ok.IsValid);
        Assert.Equal(payload, ok.Frame!.Payload);

        // Replay must fail
        Assert.False(VideoFrameProtocol.DecodeAndVerifyFrame(packet, key, 1UL).IsValid);

        // Tampered header AAD must fail GCM tag verification
        var tamperedHeader = (byte[])packet.Clone();
        tamperedHeader[24] ^= 0x01;
        Assert.False(VideoFrameProtocol.DecodeAndVerifyFrame(tamperedHeader, key, 0UL).IsValid);

        // Wrong session key must fail
        var wrongKey = VideoFrameProtocol.DeriveSessionVideoKey("sess-other", "other-secret");
        Assert.False(VideoFrameProtocol.DecodeAndVerifyFrame(packet, wrongKey, 0UL).IsValid);
    }

    [Fact]
    public void BoundedQueuePreservesConfigAndWaitsForKeyframe()
    {
        var queue = new BoundedVideoFrameQueue(maxFrames: 4);
        var cfg = new VideoFrameProtocol.DecodedVideoFrame(
            new VideoFrameProtocol.FrameHeader(1, 1, VideoFrameProtocol.FlagCodecConfig | VideoFrameProtocol.FlagEncryptedAesGcm, 1, 0, 1280, 720, 20),
            new byte[] { 0x00, 0x00, 0x00, 0x01, 0x67 });
        var delta = new VideoFrameProtocol.DecodedVideoFrame(
            new VideoFrameProtocol.FrameHeader(1, 1, VideoFrameProtocol.FlagEncryptedAesGcm, 2, 16000, 1280, 720, 20),
            new byte[] { 0x00, 0x00, 0x00, 0x01, 0x41 });
        var keyframe = new VideoFrameProtocol.DecodedVideoFrame(
            new VideoFrameProtocol.FrameHeader(1, 1, VideoFrameProtocol.FlagKeyframe | VideoFrameProtocol.FlagEncryptedAesGcm, 3, 33000, 1280, 720, 20),
            new byte[] { 0x00, 0x00, 0x00, 0x01, 0x65 });

        Assert.True(queue.Enqueue(cfg));
        Assert.False(queue.Enqueue(delta)); // dropped while waiting for keyframe
        Assert.True(queue.Enqueue(keyframe));
        Assert.Equal(1, queue.DroppedFrames);
        Assert.True(queue.Dequeue()!.Header.IsCodecConfig);
        Assert.True(queue.Dequeue()!.Header.IsKeyframe);
    }
}
