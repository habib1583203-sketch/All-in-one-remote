using System.Net.WebSockets;
using System.Text;
using System.Text.Json;

namespace AllInOneRemote.WindowsReceiver;

/// <summary>
/// Abstraction for H.264 Annex-B decoding & rendering on Windows.
/// Concrete native Media Foundation / Direct3D11 rendering requires compiling and testing
/// on Windows 10/11 with the .NET 8 SDK.
/// </summary>
public interface IVideoFrameDecoder : IDisposable
{
    bool IsHardwareRendererAvailable { get; }
    string StatusNote { get; }
    void SubmitFrame(VideoFrameProtocol.DecodedVideoFrame frame);
}

/// <summary>
/// Honest fallback decoder used until native Media Foundation H.264 rendering is built on Windows.
/// Validates and counts real decrypted frames without claiming pixels were rendered to a window.
/// </summary>
public sealed class UnboundVideoFrameDecoder : IVideoFrameDecoder
{
    public bool IsHardwareRendererAvailable => false;
    public string StatusNote => "Native Media Foundation H.264 window renderer pending Windows 10/11 .NET 8 build.";
    public long ReceivedCodecConfigs { get; private set; }
    public long ReceivedKeyframes { get; private set; }
    public long ReceivedDeltaFrames { get; private set; }

    public void SubmitFrame(VideoFrameProtocol.DecodedVideoFrame frame)
    {
        if (frame.Header.IsCodecConfig) ReceivedCodecConfigs++;
        else if (frame.Header.IsKeyframe) ReceivedKeyframes++;
        else if (!frame.Header.IsEndOfStream) ReceivedDeltaFrames++;
    }

    public void Dispose() { }
}

/// <summary>
/// Bounded keyframe-aware queue preventing unbounded memory growth on slow decoders.
/// </summary>
public sealed class BoundedVideoFrameQueue
{
    private readonly int _maxFrames;
    private readonly LinkedList<VideoFrameProtocol.DecodedVideoFrame> _queue = new();
    private readonly object _lock = new();
    private bool _awaitingKeyframe = true;

    public int DroppedFrames { get; private set; }

    public BoundedVideoFrameQueue(int maxFrames = 14)
    {
        _maxFrames = Math.Max(2, maxFrames);
    }

    public bool Enqueue(VideoFrameProtocol.DecodedVideoFrame frame)
    {
        lock (_lock)
        {
            if (frame.Header.IsCodecConfig || frame.Header.IsEndOfStream)
            {
                _queue.AddLast(frame);
                return true;
            }
            if (_awaitingKeyframe && !frame.Header.IsKeyframe)
            {
                DroppedFrames++;
                return false;
            }
            if (frame.Header.IsKeyframe) _awaitingKeyframe = false;

            while (_queue.Count >= _maxFrames)
            {
                var node = _queue.First;
                while (node is not null && node.Value.Header.IsCodecConfig) node = node.Next;
                if (node is null)
                {
                    DroppedFrames++;
                    return false;
                }
                if (node.Value.Header.IsKeyframe) _awaitingKeyframe = true;
                _queue.Remove(node);
                DroppedFrames++;
            }
            _queue.AddLast(frame);
            return true;
        }
    }

    public VideoFrameProtocol.DecodedVideoFrame? Dequeue()
    {
        lock (_lock)
        {
            if (_queue.First is null) return null;
            var val = _queue.First.Value;
            _queue.RemoveFirst();
            return val;
        }
    }

    public void Clear()
    {
        lock (_lock)
        {
            _queue.Clear();
            _awaitingKeyframe = true;
        }
    }
}

/// <summary>
/// Authenticated WebSocket handler for /v1/video matching Android WssVideoStreamClient.
/// Requires a valid VIDEO_HELLO HMAC handshake on an active session with "screen_share" scope
/// before decrypting and forwarding AVSR v1 binary frames into IVideoFrameDecoder.
/// </summary>
public sealed class VideoStreamEndpoint
{
    private readonly ReceiverSessionHost _sessionHost;
    private readonly IVideoFrameDecoder _decoder;
    private readonly BoundedVideoFrameQueue _queue = new();

    public VideoStreamEndpoint(ReceiverSessionHost sessionHost, IVideoFrameDecoder decoder)
    {
        _sessionHost = sessionHost;
        _decoder = decoder;
    }

    public async Task HandleWebSocketAsync(WebSocket socket, CancellationToken ct)
    {
        var buffer = new byte[VideoFrameProtocol.MaxPacketBytes];
        ActiveSession? authorizedSession = null;
        byte[]? videoKey = null;
        ulong lastSequence = 0;

        try
        {
            while (socket.State == WebSocketState.Open && !ct.IsCancellationRequested)
            {
                using var ms = new MemoryStream();
                WebSocketReceiveResult result;
                do
                {
                    result = await socket.ReceiveAsync(buffer, ct);
                    if (result.MessageType == WebSocketMessageType.Close)
                    {
                        await socket.CloseAsync(WebSocketCloseStatus.NormalClosure, "bye", ct);
                        return;
                    }
                    if (ms.Length + result.Count > VideoFrameProtocol.MaxPacketBytes)
                    {
                        await socket.CloseAsync(WebSocketCloseStatus.MessageTooBig, "Frame too large", ct);
                        return;
                    }
                    ms.Write(buffer, 0, result.Count);
                } while (!result.EndOfMessage);

                var bytes = ms.ToArray();
                if (result.MessageType == WebSocketMessageType.Text)
                {
                    var text = Encoding.UTF8.GetString(bytes);
                    var (ok, reason, session) = VerifyVideoHello(text);
                    var ackJson = JsonSerializer.Serialize(new
                    {
                        type = "VIDEO_ACK",
                        accepted = ok,
                        rendererAvailable = _decoder.IsHardwareRendererAvailable,
                        reason
                    });
                    await socket.SendAsync(Encoding.UTF8.GetBytes(ackJson), WebSocketMessageType.Text, true, ct);
                    if (!ok || session is null)
                    {
                        await socket.CloseAsync(WebSocketCloseStatus.PolicyViolation, reason, ct);
                        return;
                    }
                    authorizedSession = session;
                    videoKey = VideoFrameProtocol.DeriveSessionVideoKey(session.SessionId, session.HmacSecretBase64);
                    lastSequence = 0;
                    _queue.Clear();
                }
                else if (result.MessageType == WebSocketMessageType.Binary)
                {
                    if (authorizedSession is null || videoKey is null)
                    {
                        await socket.CloseAsync(WebSocketCloseStatus.PolicyViolation, "Authenticate VIDEO_HELLO first.", ct);
                        return;
                    }
                    var check = VideoFrameProtocol.DecodeAndVerifyFrame(bytes, videoKey, lastSequence);
                    if (!check.IsValid || check.Frame is null)
                    {
                        Console.WriteLine($"VIDEO SECURITY: Rejected frame ({check.Code}): {check.Reason}");
                        continue;
                    }
                    lastSequence = check.Frame.Header.Sequence;
                    if (_queue.Enqueue(check.Frame))
                    {
                        while (_queue.Dequeue() is { } next)
                            _decoder.SubmitFrame(next);
                    }
                    if (check.Frame.Header.IsEndOfStream) break;
                }
            }
        }
        finally
        {
            _queue.Clear();
        }
    }

    private (bool Ok, string Reason, ActiveSession? Session) VerifyVideoHello(string rawJson)
    {
        try
        {
            using var doc = JsonDocument.Parse(rawJson);
            var root = doc.RootElement;
            if (!root.TryGetProperty("type", out var typeProp) || typeProp.GetString() != "VIDEO_HELLO")
                return (false, "Expected VIDEO_HELLO handshake.", null);
            if (!root.TryGetProperty("payload", out var payloadProp) ||
                !root.TryGetProperty("signature", out var sigProp))
                return (false, "Missing handshake payload or signature.", null);

            var sessionId = payloadProp.GetProperty("sessionId").GetString() ?? "";
            var version = payloadProp.GetProperty("protocolVersion").GetString() ?? "";
            var codec = payloadProp.GetProperty("codec").GetString() ?? "";
            if (version != ProtocolCrypto.ProtocolVersion)
                return (false, $"Unsupported protocol version '{version}'.", null);
            if (!string.Equals(codec, "h264", StringComparison.OrdinalIgnoreCase))
                return (false, "Only H.264 Annex-B video is supported.", null);

            var session = _sessionHost.ListActiveSessions().FirstOrDefault(s => s.SessionId == sessionId);
            if (session is null)
                return (false, "Session not found or expired.", null);
            if (!session.ApprovedScopes.Contains("screen_share"))
                return (false, "Session does not include 'screen_share' scope.", null);

            var sigOk = ProtocolCrypto.VerifyHmacSha256Base64(
                payloadProp.GetRawText(),
                session.HmacSecretBase64,
                sigProp.GetString() ?? "");
            if (!sigOk)
                return (false, "Handshake HMAC verification failed.", null);

            return (true, _decoder.StatusNote, session);
        }
        catch
        {
            return (false, "Malformed VIDEO_HELLO payload.", null);
        }
    }
}
