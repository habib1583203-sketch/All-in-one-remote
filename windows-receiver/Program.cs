namespace AllInOneRemote.WindowsReceiver;

public static class Program
{
    public static async Task Main(string[] args)
    {
        Console.WriteLine("ALL IN ONE REMOTE — Windows PC Receiver (Protocol v1.0.0)");
        Console.WriteLine("Visible consent mode only. No stealth/hidden remote access.");

        var sessionHost = new ReceiverSessionHost();
        var inputAdapter = new WindowsInputAdapter();
        var prefix = args.FirstOrDefault(a => a.StartsWith("--listen=", StringComparison.OrdinalIgnoreCase))
            ?.Substring("--listen=".Length)
            ?? "https://+:8443/v1/";

        var pin = sessionHost.GeneratePairingPin(TimeSpan.FromMinutes(2));
        Console.WriteLine($"Initial single-use pairing PIN: {pin}");
        Console.WriteLine($"Configured WebSocket prefix: {prefix}");
        Console.WriteLine("Bind an OS-trusted TLS certificate (netsh http add sslcert) before starting LAN listener.");
        Console.WriteLine("Commands: pin | approve <pin> <peerName> <scopesCsv> | sessions | disconnect-all | quit");

        using var cts = new CancellationTokenSource();
        var startServer = args.Contains("--serve", StringComparer.OrdinalIgnoreCase);
        Task? serverTask = null;
        if (startServer)
        {
            var server = new TransportServer(prefix, sessionHost, inputAdapter);
            serverTask = server.RunAsync(cts.Token);
        }

        while (!cts.IsCancellationRequested)
        {
            var rawLine = Console.ReadLine()?.Trim();
            var line = rawLine?.ToLowerInvariant();
            if (line is null or "quit" or "exit")
            {
                cts.Cancel();
                break;
            }
            if (rawLine is not null && rawLine.StartsWith("approve ", StringComparison.OrdinalIgnoreCase))
            {
                var parts = rawLine.Split(' ', 4, StringSplitOptions.RemoveEmptyEntries);
                if (parts.Length < 4)
                {
                    Console.WriteLine("Usage: approve <pin> <peerName> <scopesCsv>");
                }
                else
                {
                    var scopes = parts[3].Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries);
                    var session = sessionHost.ApprovePairing(parts[1], parts[2], scopes, false, TimeSpan.FromMinutes(30));
                    Console.WriteLine(session is null
                        ? "Pairing denied (invalid/expired PIN or lockout)."
                        : $"Approved session {session.SessionId} for {session.PeerName} [{string.Join(",", session.ApprovedScopes)}], expires {session.ExpiresAtUtc:O}.");
                }
                continue;
            }
            switch (line)
            {
                case "pin":
                    Console.WriteLine($"New single-use PIN: {sessionHost.GeneratePairingPin(TimeSpan.FromMinutes(2))}");
                    break;
                case "sessions":
                    var active = sessionHost.ListActiveSessions();
                    Console.WriteLine($"Active sessions: {active.Count}");
                    foreach (var s in active)
                        Console.WriteLine($" - {s.PeerName} [{string.Join(",", s.ApprovedScopes)}] expires {s.ExpiresAtUtc:O}");
                    break;
                case "disconnect-all":
                    sessionHost.DisconnectAll();
                    Console.WriteLine("All active sessions revoked.");
                    break;
            }
        }

        if (serverTask is not null)
        {
            try { await serverTask; } catch (OperationCanceledException) { }
        }
    }
}
