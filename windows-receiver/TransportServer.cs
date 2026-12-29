using System.Net;
using System.Net.WebSockets;
using System.Text;
using System.Text.Json;

namespace AllInOneRemote.WindowsReceiver;

/// <summary>
/// WebSocket transport server listening on /v1/session matching Android OkHttp client.
/// Terminate TLS via Windows HTTP.sys certificate binding (netsh http add sslcert) before LAN exposure.
/// </summary>
public sealed class TransportServer
{
    private const int MaxMessageBytes = 64 * 1024;
    private readonly ReceiverSessionHost _sessionHost;
    private readonly WindowsInputAdapter _inputAdapter;
    private readonly VideoStreamEndpoint _videoEndpoint;
    private readonly HttpListener _listener = new();

    public TransportServer(
        string prefix,
        ReceiverSessionHost sessionHost,
        WindowsInputAdapter inputAdapter,
        VideoStreamEndpoint? videoEndpoint = null)
    {
        _listener.Prefixes.Add(prefix);
        _sessionHost = sessionHost;
        _inputAdapter = inputAdapter;
        _videoEndpoint = videoEndpoint ?? new VideoStreamEndpoint(sessionHost, new UnboundVideoFrameDecoder());
    }

    public async Task RunAsync(CancellationToken ct)
    {
        _listener.Start();
        Console.WriteLine($"WebSocket endpoints listening on {string.Join(", ", _listener.Prefixes)} (/v1/session, /v1/video)");
        try
        {
            while (!ct.IsCancellationRequested)
            {
                var ctx = await _listener.GetContextAsync().WaitAsync(ct);
                var path = ctx.Request.Url?.AbsolutePath;
                if (!ctx.Request.IsWebSocketRequest)
                {
                    ctx.Response.StatusCode = 404;
                    ctx.Response.Close();
                    continue;
                }
                if (string.Equals(path, "/v1/session", StringComparison.Ordinal))
                {
                    _ = Task.Run(() => HandleWebSocketAsync(ctx, ct), ct);
                }
                else if (string.Equals(path, "/v1/video", StringComparison.Ordinal))
                {
                    _ = Task.Run(() => HandleVideoWebSocketAsync(ctx, ct), ct);
                }
                else
                {
                    ctx.Response.StatusCode = 404;
                    ctx.Response.Close();
                }
            }
        }
        catch (OperationCanceledException)
        {
            // Clean shutdown
        }
        finally
        {
            _listener.Stop();
            _listener.Close();
        }
    }

    private async Task HandleWebSocketAsync(HttpListenerContext ctx, CancellationToken ct)
    {
        WebSocketContext wsCtx;
        try
        {
            wsCtx = await ctx.AcceptWebSocketAsync(subProtocol: null);
        }
        catch
        {
            ctx.Response.StatusCode = 400;
            ctx.Response.Close();
            return;
        }

        using var socket = wsCtx.WebSocket;
        var buffer = new byte[MaxMessageBytes];
        try
        {
            while (socket.State == WebSocketState.Open && !ct.IsCancellationRequested)
            {
                var result = await socket.ReceiveAsync(buffer, ct);
                if (result.MessageType == WebSocketMessageType.Close)
                {
                    await socket.CloseAsync(WebSocketCloseStatus.NormalClosure, "bye", ct);
                    break;
                }
                if (result.Count >= MaxMessageBytes || !result.EndOfMessage)
                {
                    await socket.CloseAsync(WebSocketCloseStatus.MessageTooBig, "Envelope too large", ct);
                    break;
                }

                var rawJson = Encoding.UTF8.GetString(buffer, 0, result.Count);
                ProtocolEnvelope? envelope;
                try
                {
                    envelope = JsonSerializer.Deserialize<ProtocolEnvelope>(rawJson);
                }
                catch
                {
                    await socket.CloseAsync(WebSocketCloseStatus.InvalidPayloadData, "Invalid JSON", ct);
                    break;
                }

                if (envelope is null)
                    continue;

                var (allowed, status, detail, session) = _sessionHost.VerifyAndAuthorizeEnvelope(envelope);
                CommandPayload? cmd = null;
                try { cmd = envelope.Payload.Deserialize<CommandPayload>(); } catch { }

                string replyStatus = status;
                string? replyErr = allowed ? null : detail;
                string msgType = allowed ? "COMMAND_ACK" : "ERROR";

                if (allowed && cmd is not null)
                {
                    if (string.Equals(cmd.Action, "DISCONNECT", StringComparison.OrdinalIgnoreCase))
                    {
                        replyStatus = "ACTION_CONFIRMED";
                        replyErr = null;
                        msgType = "COMMAND_ACK";
                    }
                    else
                    {
                        var exec = _inputAdapter.Execute(cmd);
                        replyStatus = exec.Status;
                        replyErr = exec.Success ? null : exec.Detail;
                        msgType = exec.Success ? "COMMAND_RESULT" : "ERROR";
                    }
                }

                if (session is not null)
                {
                    var replyPayload = new CommandPayload(
                        CommandId: cmd?.CommandId ?? "unknown",
                        TargetDeviceId: cmd?.TargetDeviceId,
                        Action: cmd?.Action ?? "UNKNOWN",
                        Parameters: null,
                        RequiredScope: cmd?.RequiredScope,
                        RequiresConfirmation: false,
                        Status: replyStatus,
                        ErrorCode: allowed && replyErr is null ? null : "DENIED_OR_FAILED",
                        ErrorMessage: replyErr
                    );
                    var replyJson = ProtocolCrypto.BuildSignedResponseJson(
                        session.SessionId,
                        session.HmacSecretBase64,
                        msgType,
                        replyPayload);
                    var outBytes = Encoding.UTF8.GetBytes(replyJson);
                    await socket.SendAsync(outBytes, WebSocketMessageType.Text, endOfMessage: true, ct);
                }
                else
                {
                    await socket.CloseAsync(WebSocketCloseStatus.PolicyViolation, detail, ct);
                    break;
                }
            }
        }
        catch
        {
            // Peer dropped connection or shutdown requested
        }
    }

    private async Task HandleVideoWebSocketAsync(HttpListenerContext ctx, CancellationToken ct)
    {
        WebSocketContext wsCtx;
        try
        {
            wsCtx = await ctx.AcceptWebSocketAsync(subProtocol: null);
        }
        catch
        {
            ctx.Response.StatusCode = 400;
            ctx.Response.Close();
            return;
        }

        using var socket = wsCtx.WebSocket;
        try
        {
            await _videoEndpoint.HandleWebSocketAsync(socket, ct);
        }
        catch
        {
            // Peer dropped video stream or shutdown requested
        }
    }
}
