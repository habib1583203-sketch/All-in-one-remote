using System.Buffers.Binary;
using System.Security.Cryptography;
using System.Text;

namespace AllInOneRemote.WindowsReceiver;

/// <summary>
/// Exact byte-for-byte C# port of the shared AVSR v1 binary video frame protocol
/// matching Android Kotlin (VideoFrameProtocol.kt) and Web Dashboard (videoRelay.mjs).
///
/// Header (32 bytes, big-endian):
///   [0..3]   "AVSR" magic
///   [4]      Version (0x01)
///   [5]      Codec (0x01 = H.264 Annex-B)
///   [6]      Flags (0x01 KEYFRAME, 0x02 CODEC_CONFIG, 0x04 ENCRYPTED_AES_GCM, 0x08 EOS)
///   [7]      Reserved (0x00)
///   [8..15]  Sequence (uint64 BE)
///   [16..23] PresentationTimeUs (int64 BE)
///   [24..25] Width (uint16 BE)
///   [26..27] Height (uint16 BE)
///   [28..31] BodyLength (uint32 BE, ciphertext + 16-byte GCM tag)
///   [32..43] 12-byte GCM IV (4-byte prefix || 8-byte sequence)
///   [44..]   AES-256-GCM ciphertext + 16-byte tag (AAD = header[0..31])
/// </summary>
public static class VideoFrameProtocol
{
    public static readonly byte[] Magic = { 0x41, 0x56, 0x53, 0x52 }; // "AVSR"
    public const byte Version = 0x01;
    public const byte CodecH264AnnexB = 0x01;

    public const byte FlagKeyframe = 0x01;
    public const byte FlagCodecConfig = 0x02;
    public const byte FlagEncryptedAesGcm = 0x04;
    public const byte FlagEndOfStream = 0x08;

    public const int HeaderSize = 32;
    public const int IvSize = 12;
    public const int GcmTagSize = 16;
    public const int MaxDimension = 8192;
    public const int MaxBodyBytes = 2 * 1024 * 1024;
    public const int MaxPacketBytes = HeaderSize + IvSize + MaxBodyBytes;

    public sealed record FrameHeader(
        byte Version,
        byte Codec,
        byte Flags,
        ulong Sequence,
        long PresentationTimeUs,
        ushort Width,
        ushort Height,
        uint BodyLength
    )
    {
        public bool IsKeyframe => (Flags & FlagKeyframe) != 0;
        public bool IsCodecConfig => (Flags & FlagCodecConfig) != 0;
        public bool IsEncrypted => (Flags & FlagEncryptedAesGcm) != 0;
        public bool IsEndOfStream => (Flags & FlagEndOfStream) != 0;
    }

    public sealed record DecodedVideoFrame(FrameHeader Header, byte[] Payload);

    public sealed record ValidationResult(bool IsValid, string Code, string Reason, DecodedVideoFrame? Frame);

    public static byte[] DeriveSessionVideoKey(string sessionId, string hmacSecretBase64)
    {
        if (string.IsNullOrWhiteSpace(sessionId) || string.IsNullOrWhiteSpace(hmacSecretBase64))
            throw new ArgumentException("Session ID and HMAC secret must not be empty.");

        var material = Encoding.UTF8.GetBytes($"aior-video-v1|{sessionId}|{hmacSecretBase64}");
        return SHA256.HashData(material);
    }

    public static byte[] EncodeEncryptedFrame(
        ReadOnlySpan<byte> sessionKey,
        ReadOnlySpan<byte> noncePrefix,
        ulong sequence,
        long presentationTimeUs,
        ushort width,
        ushort height,
        bool isKeyframe,
        bool isCodecConfig,
        bool isEndOfStream,
        ReadOnlySpan<byte> plaintextPayload)
    {
        if (sessionKey.Length != 32) throw new ArgumentException("AES-256 key must be 32 bytes.");
        if (noncePrefix.Length != 4) throw new ArgumentException("Nonce prefix must be 4 bytes.");
        if (sequence == 0) throw new ArgumentOutOfRangeException(nameof(sequence));
        if (presentationTimeUs < 0) throw new ArgumentOutOfRangeException(nameof(presentationTimeUs));
        if (width > MaxDimension || height > MaxDimension) throw new ArgumentOutOfRangeException(nameof(width));

        var bodyLength = plaintextPayload.Length + GcmTagSize;
        if (bodyLength > MaxBodyBytes) throw new ArgumentException("Frame payload exceeds max size.");

        byte flags = FlagEncryptedAesGcm;
        if (isKeyframe) flags |= FlagKeyframe;
        if (isCodecConfig) flags |= FlagCodecConfig;
        if (isEndOfStream) flags |= FlagEndOfStream;

        var packet = new byte[HeaderSize + IvSize + bodyLength];
        var header = packet.AsSpan(0, HeaderSize);
        Magic.CopyTo(header);
        header[4] = Version;
        header[5] = CodecH264AnnexB;
        header[6] = flags;
        header[7] = 0x00;
        BinaryPrimitives.WriteUInt64BigEndian(header.Slice(8, 8), sequence);
        BinaryPrimitives.WriteInt64BigEndian(header.Slice(16, 8), presentationTimeUs);
        BinaryPrimitives.WriteUInt16BigEndian(header.Slice(24, 2), width);
        BinaryPrimitives.WriteUInt16BigEndian(header.Slice(26, 2), height);
        BinaryPrimitives.WriteUInt32BigEndian(header.Slice(28, 4), (uint)bodyLength);

        var iv = packet.AsSpan(HeaderSize, IvSize);
        noncePrefix.CopyTo(iv.Slice(0, 4));
        BinaryPrimitives.WriteUInt64BigEndian(iv.Slice(4, 8), sequence);

        var ciphertext = packet.AsSpan(HeaderSize + IvSize, plaintextPayload.Length);
        var tag = packet.AsSpan(HeaderSize + IvSize + plaintextPayload.Length, GcmTagSize);

        using var aes = new AesGcm(sessionKey, GcmTagSize);
        aes.Encrypt(iv, plaintextPayload, ciphertext, tag, header);
        return packet;
    }

    public static ValidationResult DecodeAndVerifyFrame(
        ReadOnlySpan<byte> packet,
        ReadOnlySpan<byte> sessionKey,
        ulong lastAcceptedSequence)
    {
        if (sessionKey.Length != 32)
            return new ValidationResult(false, "INVALID_KEY", "Invalid session encryption key.", null);
        if (packet.Length < HeaderSize + IvSize + GcmTagSize)
            return new ValidationResult(false, "TRUNCATED", "Packet shorter than minimum AVSR frame.", null);
        if (packet.Length > MaxPacketBytes)
            return new ValidationResult(false, "OVERSIZED", "Packet exceeds maximum allowed frame size.", null);
        if (!packet.Slice(0, 4).SequenceEqual(Magic))
            return new ValidationResult(false, "BAD_MAGIC", "Invalid AVSR magic header.", null);

        var version = packet[4];
        if (version != Version)
            return new ValidationResult(false, "UNSUPPORTED_VERSION", "Unsupported video protocol version.", null);
        var codec = packet[5];
        if (codec != CodecH264AnnexB)
            return new ValidationResult(false, "UNSUPPORTED_CODEC", "Unsupported video codec ID.", null);
        var flags = packet[6];
        if (packet[7] != 0x00)
            return new ValidationResult(false, "BAD_HEADER", "Non-zero reserved header byte.", null);
        if ((flags & FlagEncryptedAesGcm) == 0)
            return new ValidationResult(false, "UNENCRYPTED", "Unencrypted video frames are rejected.", null);

        var sequence = BinaryPrimitives.ReadUInt64BigEndian(packet.Slice(8, 8));
        if (sequence == 0 || sequence <= lastAcceptedSequence)
            return new ValidationResult(false, "REPLAY_OR_ORDER", "Frame sequence rejected (replay or out of order).", null);

        var ptsUs = BinaryPrimitives.ReadInt64BigEndian(packet.Slice(16, 8));
        if (ptsUs < 0)
            return new ValidationResult(false, "BAD_TIMESTAMP", "Negative presentation timestamp.", null);

        var width = BinaryPrimitives.ReadUInt16BigEndian(packet.Slice(24, 2));
        var height = BinaryPrimitives.ReadUInt16BigEndian(packet.Slice(26, 2));
        if (width > MaxDimension || height > MaxDimension)
            return new ValidationResult(false, "BAD_DIMENSIONS", "Frame dimensions exceed safe bounds.", null);

        var bodyLength = BinaryPrimitives.ReadUInt32BigEndian(packet.Slice(28, 4));
        if (bodyLength < GcmTagSize || bodyLength > MaxBodyBytes)
            return new ValidationResult(false, "BAD_BODY_LENGTH", "Declared body length out of bounds.", null);

        var expectedTotal = HeaderSize + IvSize + (int)bodyLength;
        if (packet.Length != expectedTotal)
            return new ValidationResult(false, "LENGTH_MISMATCH", "Packet length does not match header.", null);

        var header = new FrameHeader(version, codec, flags, sequence, ptsUs, width, height, bodyLength);
        var aad = packet.Slice(0, HeaderSize);
        var iv = packet.Slice(HeaderSize, IvSize);
        var cipherLen = (int)bodyLength - GcmTagSize;
        var ciphertext = packet.Slice(HeaderSize + IvSize, cipherLen);
        var tag = packet.Slice(HeaderSize + IvSize + cipherLen, GcmTagSize);
        var plaintext = new byte[cipherLen];

        try
        {
            using var aes = new AesGcm(sessionKey, GcmTagSize);
            aes.Decrypt(iv, ciphertext, tag, plaintext, aad);
        }
        catch (CryptographicException)
        {
            return new ValidationResult(false, "AUTH_FAILED", "AES-GCM authentication failed.", null);
        }

        if (plaintext.Length == 0 && !header.IsEndOfStream)
            return new ValidationResult(false, "EMPTY_FRAME", "Empty non-EOS video frame rejected.", null);

        return new ValidationResult(true, "OK", "Authenticated.", new DecodedVideoFrame(header, plaintext));
    }
}
