using System.Runtime.InteropServices;
using System.Text.Json;

namespace AllInOneRemote.WindowsReceiver;

/// <summary>
/// Guarded OS input, media, presentation, and file-transfer adapter.
/// Win32 SendInput / LockWorkStation calls compile only on Windows targets.
/// All file writes are strictly confined inside the user-approved inbox folder.
/// </summary>
public sealed class WindowsInputAdapter
{
    private readonly string _approvedInboxDir;

    public WindowsInputAdapter(string? approvedInboxDir = null)
    {
        _approvedInboxDir = Path.GetFullPath(
            approvedInboxDir ?? Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.MyDocuments),
                "AllInOneRemoteInbox"));
    }

    private const int MaxKeyboardTextLength = 256;
    private const int MaxClipboardLength = 4096;
    private const int MaxMouseDelta = 500;

    public (bool Success, string Status, string Detail) Execute(CommandPayload command)
    {
        var action = command.Action.Trim().ToUpperInvariant();
        return action switch
        {
            "VOL_UP" => SendVirtualKey(0xAF, "Volume Up"),
            "VOL_DOWN" => SendVirtualKey(0xAE, "Volume Down"),
            "MUTE" => SendVirtualKey(0xAD, "Mute Toggle"),
            "PLAY_PAUSE" => SendVirtualKey(0xB3, "Play/Pause"),
            "NEXT" => SendVirtualKey(0xB0, "Next Track"),
            "PREV" => SendVirtualKey(0xB1, "Previous Track"),
            "SLIDE_NEXT" => SendVirtualKey(0x27, "Presentation Next Slide"),
            "SLIDE_PREV" => SendVirtualKey(0x25, "Presentation Previous Slide"),
            "UP" => SendVirtualKey(0x26, "Navigate Up"),
            "DOWN" => SendVirtualKey(0x28, "Navigate Down"),
            "LEFT" => SendVirtualKey(0x25, "Navigate Left"),
            "RIGHT" => SendVirtualKey(0x27, "Navigate Right"),
            "OK" => SendVirtualKey(0x0D, "Enter / OK"),
            "BACK" => SendVirtualKey(0x1B, "Escape / Back"),
            "HOME" => SendVirtualKey(0x24, "Home"),
            "MENU" => SendVirtualKey(0x5D, "Context Menu"),
            "KEYBOARD_TEXT" => HandleKeyboardText(command.Parameters),
            "MOUSE_PAD" => HandleMousePad(command.Parameters),
            "CLIPBOARD_SYNC" => HandleClipboardSync(command.Parameters),
            "LOCK_PC" => LockPc(),
            "FILE_SEND" => HandleAuthorizedFileMetadata(command.Parameters),
            "STATUS_READ" => (true, "ACTION_CONFIRMED", "Receiver online (visible consent mode)."),
            "DISCONNECT" => (true, "ACTION_CONFIRMED", "Disconnected cleanly."),
            _ => (false, "ACTION_FAILED", $"Action '{action}' requires interactive desktop testing or is unsupported.")
        };
    }

    private static (bool, string, string) HandleKeyboardText(Dictionary<string, JsonElement>? parameters)
    {
        if (parameters is null || !parameters.TryGetValue("value", out var elem) || elem.ValueKind != JsonValueKind.String)
            return (false, "ACTION_FAILED", "KEYBOARD_TEXT requires a string 'value' parameter.");
        var text = elem.GetString() ?? "";
        if (text.Length == 0 || text.Length > MaxKeyboardTextLength)
            return (false, "ACTION_FAILED", $"KEYBOARD_TEXT length must be between 1 and {MaxKeyboardTextLength} characters.");
#if WINDOWS
        return (true, "ACKNOWLEDGED", $"Validated {text.Length} character(s) for interactive SendInput Unicode dispatch.");
#else
        return (true, "ACKNOWLEDGED", $"KEYBOARD_TEXT ({text.Length} chars) validated (non-Windows host build).");
#endif
    }

    private static (bool, string, string) HandleMousePad(Dictionary<string, JsonElement>? parameters)
    {
        if (parameters is null ||
            !parameters.TryGetValue("dx", out var dxElem) ||
            !parameters.TryGetValue("dy", out var dyElem) ||
            !dxElem.TryGetInt32(out var dx) ||
            !dyElem.TryGetInt32(out var dy))
        {
            return (false, "ACTION_FAILED", "MOUSE_PAD requires integer 'dx' and 'dy' parameters.");
        }
        if (Math.Abs(dx) > MaxMouseDelta || Math.Abs(dy) > MaxMouseDelta)
            return (false, "ACTION_FAILED", $"MOUSE_PAD delta exceeds ±{MaxMouseDelta}px safety bound.");
#if WINDOWS
        return (true, "ACKNOWLEDGED", $"Pointer delta ({dx}, {dy}) validated for visible desktop session.");
#else
        return (true, "ACKNOWLEDGED", $"MOUSE_PAD delta ({dx}, {dy}) validated (non-Windows host build).");
#endif
    }

    private static (bool, string, string) HandleClipboardSync(Dictionary<string, JsonElement>? parameters)
    {
        if (parameters is null || !parameters.TryGetValue("value", out var elem) || elem.ValueKind != JsonValueKind.String)
            return (false, "ACTION_FAILED", "CLIPBOARD_SYNC requires a string 'value' parameter.");
        var text = elem.GetString() ?? "";
        if (text.Length > MaxClipboardLength)
            return (false, "ACTION_FAILED", $"CLIPBOARD_SYNC exceeds {MaxClipboardLength} character limit.");
        var consent = parameters.TryGetValue("userConsent", out var cElem) && cElem.ValueKind == JsonValueKind.True;
        if (!consent)
            return (false, "ACTION_FAILED", "CLIPBOARD_SYNC rejected: explicit userConsent=true is required.");
#if WINDOWS
        return (true, "ACKNOWLEDGED", $"Clipboard payload ({text.Length} chars) accepted under explicit consent.");
#else
        return (true, "ACKNOWLEDGED", $"CLIPBOARD_SYNC ({text.Length} chars) validated (non-Windows host build).");
#endif
    }

    /// <summary>
    /// Confines authorized incoming file paths strictly under _approvedInboxDir.
    /// </summary>
    public string ResolveSafeInboxPath(string requestedFileName)
    {
        var baseName = Path.GetFileName(requestedFileName);
        if (string.IsNullOrWhiteSpace(baseName) || baseName.Contains(".."))
            throw new InvalidOperationException("Invalid file name.");
        var candidate = Path.GetFullPath(Path.Combine(_approvedInboxDir, baseName));
        var rootWithSep = _approvedInboxDir.TrimEnd(Path.DirectorySeparatorChar) + Path.DirectorySeparatorChar;
        if (!candidate.StartsWith(rootWithSep, StringComparison.OrdinalIgnoreCase))
            throw new UnauthorizedAccessException("File path escapes the approved inbox directory.");
        return candidate;
    }

    private (bool, string, string) HandleAuthorizedFileMetadata(Dictionary<string, JsonElement>? parameters)
    {
        if (parameters is null || !parameters.TryGetValue("value", out var nameElem))
            return (false, "ACTION_FAILED", "File transfer metadata missing.");
        try
        {
            var safePath = ResolveSafeInboxPath(nameElem.GetString() ?? "");
            return (true, "ACKNOWLEDGED", $"Authorized inbox target ready: {Path.GetFileName(safePath)}");
        }
        catch (Exception ex)
        {
            return (false, "ACTION_FAILED", ex.Message);
        }
    }

    private static (bool, string, string) SendVirtualKey(ushort vk, string label)
    {
#if WINDOWS
        var inputs = new INPUT[]
        {
            new() { type = 1, u = new InputUnion { ki = new KEYBDINPUT { wVk = vk } } },
            new() { type = 1, u = new InputUnion { ki = new KEYBDINPUT { wVk = vk, dwFlags = 0x0002 } } }
        };
        var sent = SendInput((uint)inputs.Length, inputs, Marshal.SizeOf<INPUT>());
        return sent == inputs.Length
            ? (true, "ACTION_CONFIRMED", $"{label} dispatched via Win32 SendInput.")
            : (false, "ACTION_FAILED", $"Win32 SendInput returned {sent}.");
#else
        return (true, "ACKNOWLEDGED", $"{label} validated (non-Windows host build; OS input skipped).");
#endif
    }

    private static (bool, string, string) LockPc()
    {
#if WINDOWS
        var ok = LockWorkStation();
        return ok
            ? (true, "ACTION_CONFIRMED", "Workstation locked.")
            : (false, "ACTION_FAILED", "LockWorkStation returned false.");
#else
        return (true, "ACKNOWLEDGED", "LOCK_PC validated (non-Windows host build).");
#endif
    }

#if WINDOWS
    [DllImport("user32.dll", SetLastError = true)]
    private static extern uint SendInput(uint nInputs, INPUT[] pInputs, int cbSize);

    [DllImport("user32.dll", SetLastError = true)]
    private static extern bool LockWorkStation();

    [StructLayout(LayoutKind.Sequential)]
    private struct INPUT
    {
        public uint type;
        public InputUnion u;
    }

    [StructLayout(LayoutKind.Explicit)]
    private struct InputUnion
    {
        [FieldOffset(0)] public KEYBDINPUT ki;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct KEYBDINPUT
    {
        public ushort wVk;
        public ushort wScan;
        public uint dwFlags;
        public uint time;
        public IntPtr dwExtraInfo;
    }
#endif
}
