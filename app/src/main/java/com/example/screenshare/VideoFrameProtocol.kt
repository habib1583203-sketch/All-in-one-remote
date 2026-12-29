package com.example.screenshare

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Shared cross-platform binary video frame protocol ("AVSR" v1) used identically across
 * Android (Kotlin), Windows Receiver (C# .NET 8), and Web Dashboard (Node.js / WebCodecs).
 *
 * Wire Layout (32-byte big-endian header + 12-byte GCM IV + ciphertext + 16-byte GCM tag):
 *   [0..3]   Magic "AVSR" (0x41 0x56 0x53 0x52)
 *   [4]      Version (0x01)
 *   [5]      Codec (0x01 = H.264 Annex-B / video/avc)
 *   [6]      Flags (bit 0 = KEYFRAME, bit 1 = CODEC_CONFIG, bit 2 = ENCRYPTED_AES_256_GCM, bit 3 = EOS)
 *   [7]      Reserved (0x00)
 *   [8..15]  Sequence (uint64 big-endian, strictly monotonic for replay protection)
 *   [16..23] PresentationTimeUs (int64 big-endian, >= 0)
 *   [24..25] Width (uint16 big-endian, 0..8192)
 *   [26..27] Height (uint16 big-endian, 0..8192)
 *   [28..31] BodyLength (uint32 big-endian, ciphertext + 16-byte GCM tag, max 2 MiB)
 *   [32..43] 12-byte AES-256-GCM IV (4-byte session prefix || 8-byte sequence)
 *   [44..]   AES-256-GCM ciphertext with AAD = header[0..31]
 */
object VideoFrameProtocol {
    val MAGIC = byteArrayOf(0x41, 0x56, 0x53, 0x52) // "AVSR"
    const val VERSION: Byte = 0x01
    const val CODEC_H264_ANNEX_B: Byte = 0x01
    const val MIME_TYPE_H264 = "video/avc"

    const val FLAG_KEYFRAME: Int = 0x01
    const val FLAG_CODEC_CONFIG: Int = 0x02
    const val FLAG_ENCRYPTED_AES_GCM: Int = 0x04
    const val FLAG_END_OF_STREAM: Int = 0x08

    const val HEADER_SIZE = 32
    const val IV_SIZE = 12
    const val GCM_TAG_BITS = 128
    const val GCM_TAG_BYTES = 16
    const val MAX_DIMENSION = 8192
    const val MAX_BODY_BYTES = 2 * 1024 * 1024 // 2 MiB strict anti-DoS cap
    const val MAX_PACKET_BYTES = HEADER_SIZE + IV_SIZE + MAX_BODY_BYTES

    private const val KEY_DOMAIN_PREFIX = "aior-video-v1|"
    private val rng = SecureRandom()

    data class FrameHeader(
        val version: Byte,
        val codec: Byte,
        val flags: Int,
        val sequence: Long,
        val presentationTimeUs: Long,
        val width: Int,
        val height: Int,
        val bodyLength: Int
    ) {
        val isKeyframe: Boolean get() = (flags and FLAG_KEYFRAME) != 0
        val isCodecConfig: Boolean get() = (flags and FLAG_CODEC_CONFIG) != 0
        val isEncrypted: Boolean get() = (flags and FLAG_ENCRYPTED_AES_GCM) != 0
        val isEndOfStream: Boolean get() = (flags and FLAG_END_OF_STREAM) != 0
    }

    data class DecodedVideoFrame(
        val header: FrameHeader,
        val payload: ByteArray
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is DecodedVideoFrame) return false
            return header == other.header && payload.contentEquals(other.payload)
        }

        override fun hashCode(): Int = 31 * header.hashCode() + payload.contentHashCode()
    }

    sealed class FrameValidationResult {
        data class Valid(val frame: DecodedVideoFrame) : FrameValidationResult()
        data class Rejected(val code: String, val reason: String) : FrameValidationResult()
    }

    /**
     * Derives the 256-bit AES-GCM session video key deterministically from the authenticated
     * pairing session ID and per-session HMAC secret. Never logs secret material.
     */
    fun deriveSessionVideoKey(sessionId: String, hmacSecretBase64: String): ByteArray {
        require(sessionId.isNotBlank()) { "sessionId must not be blank" }
        require(hmacSecretBase64.isNotBlank()) { "hmacSecretBase64 must not be blank" }
        val material = "$KEY_DOMAIN_PREFIX$sessionId|$hmacSecretBase64".toByteArray(Charsets.UTF_8)
        return MessageDigest.getInstance("SHA-256").digest(material)
    }

    /**
     * Generates a random 4-byte nonce prefix per sender stream so 12-byte GCM IVs
     * (prefix || 8-byte monotonic sequence) are never reused within a session.
     */
    fun newNoncePrefix(): ByteArray = ByteArray(4).also(rng::nextBytes)

    /**
     * Builds an authenticated, AES-256-GCM encrypted AVSR v1 binary packet.
     */
    fun encodeEncryptedFrame(
        sessionKey: ByteArray,
        noncePrefix: ByteArray,
        sequence: Long,
        presentationTimeUs: Long,
        width: Int,
        height: Int,
        isKeyframe: Boolean,
        isCodecConfig: Boolean,
        isEndOfStream: Boolean,
        plaintextPayload: ByteArray
    ): ByteArray {
        require(sessionKey.size == 32) { "AES-256 key must be 32 bytes" }
        require(noncePrefix.size == 4) { "Nonce prefix must be 4 bytes" }
        require(sequence > 0L) { "Sequence must be > 0" }
        require(presentationTimeUs >= 0L) { "presentationTimeUs must be >= 0" }
        require(width in 0..MAX_DIMENSION && height in 0..MAX_DIMENSION) { "Dimensions out of range" }
        val bodyLength = plaintextPayload.size + GCM_TAG_BYTES
        require(bodyLength <= MAX_BODY_BYTES) { "Frame payload exceeds max allowed size" }

        var flags = FLAG_ENCRYPTED_AES_GCM
        if (isKeyframe) flags = flags or FLAG_KEYFRAME
        if (isCodecConfig) flags = flags or FLAG_CODEC_CONFIG
        if (isEndOfStream) flags = flags or FLAG_END_OF_STREAM

        val header = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.BIG_ENDIAN).apply {
            put(MAGIC)
            put(VERSION)
            put(CODEC_H264_ANNEX_B)
            put(flags.toByte())
            put(0x00.toByte())
            putLong(sequence)
            putLong(presentationTimeUs)
            putShort(width.toShort())
            putShort(height.toShort())
            putInt(bodyLength)
        }.array()

        val iv = ByteBuffer.allocate(IV_SIZE).order(ByteOrder.BIG_ENDIAN).apply {
            put(noncePrefix)
            putLong(sequence)
        }.array()

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(sessionKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(header)
        val ciphertext = cipher.doFinal(plaintextPayload)

        return ByteBuffer.allocate(HEADER_SIZE + IV_SIZE + ciphertext.size).apply {
            put(header)
            put(iv)
            put(ciphertext)
        }.array()
    }

    /**
     * Parses, authenticates (AES-256-GCM + AAD), checks strict replay monotonicity,
     * and validates bounds for an incoming AVSR v1 binary packet.
     */
    fun decodeAndVerifyFrame(
        packetBytes: ByteArray,
        sessionKey: ByteArray,
        lastAcceptedSequence: Long
    ): FrameValidationResult {
        if (sessionKey.size != 32) {
            return FrameValidationResult.Rejected("INVALID_KEY", "Invalid session encryption key.")
        }
        if (packetBytes.size < HEADER_SIZE + IV_SIZE + GCM_TAG_BYTES) {
            return FrameValidationResult.Rejected("TRUNCATED", "Packet shorter than minimum AVSR frame.")
        }
        if (packetBytes.size > MAX_PACKET_BYTES) {
            return FrameValidationResult.Rejected("OVERSIZED", "Packet exceeds maximum allowed frame size.")
        }

        // Validate magic bytes
        for (i in MAGIC.indices) {
            if (packetBytes[i] != MAGIC[i]) {
                return FrameValidationResult.Rejected("BAD_MAGIC", "Invalid AVSR magic header.")
            }
        }

        val buf = ByteBuffer.wrap(packetBytes, 0, HEADER_SIZE).order(ByteOrder.BIG_ENDIAN)
        buf.position(4)
        val version = buf.get()
        if (version != VERSION) {
            return FrameValidationResult.Rejected("UNSUPPORTED_VERSION", "Unsupported video protocol version.")
        }
        val codec = buf.get()
        if (codec != CODEC_H264_ANNEX_B) {
            return FrameValidationResult.Rejected("UNSUPPORTED_CODEC", "Unsupported video codec ID.")
        }
        val flags = buf.get().toInt() and 0xFF
        val reserved = buf.get()
        if (reserved != 0x00.toByte()) {
            return FrameValidationResult.Rejected("BAD_HEADER", "Non-zero reserved header byte.")
        }
        if ((flags and FLAG_ENCRYPTED_AES_GCM) == 0) {
            return FrameValidationResult.Rejected("UNENCRYPTED", "Unencrypted video frames are rejected.")
        }

        val sequence = buf.long
        if (sequence <= 0L || sequence <= lastAcceptedSequence) {
            return FrameValidationResult.Rejected("REPLAY_OR_ORDER", "Frame sequence rejected (replay or out of order).")
        }
        val ptsUs = buf.long
        if (ptsUs < 0L) {
            return FrameValidationResult.Rejected("BAD_TIMESTAMP", "Negative presentation timestamp.")
        }
        val width = buf.short.toInt() and 0xFFFF
        val height = buf.short.toInt() and 0xFFFF
        if (width > MAX_DIMENSION || height > MAX_DIMENSION) {
            return FrameValidationResult.Rejected("BAD_DIMENSIONS", "Frame dimensions exceed safe bounds.")
        }
        val bodyLength = buf.int
        if (bodyLength < GCM_TAG_BYTES || bodyLength > MAX_BODY_BYTES) {
            return FrameValidationResult.Rejected("BAD_BODY_LENGTH", "Declared body length out of bounds.")
        }
        val expectedTotal = HEADER_SIZE + IV_SIZE + bodyLength
        if (packetBytes.size != expectedTotal) {
            return FrameValidationResult.Rejected("LENGTH_MISMATCH", "Packet length does not match header.")
        }

        val header = FrameHeader(
            version = version,
            codec = codec,
            flags = flags,
            sequence = sequence,
            presentationTimeUs = ptsUs,
            width = width,
            height = height,
            bodyLength = bodyLength
        )

        val headerBytes = packetBytes.copyOfRange(0, HEADER_SIZE)
        val ivBytes = packetBytes.copyOfRange(HEADER_SIZE, HEADER_SIZE + IV_SIZE)
        val cipherBytes = packetBytes.copyOfRange(HEADER_SIZE + IV_SIZE, expectedTotal)

        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(sessionKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, ivBytes))
            cipher.updateAAD(headerBytes)
            val plaintext = cipher.doFinal(cipherBytes)
            if (plaintext.isEmpty() && !header.isEndOfStream) {
                FrameValidationResult.Rejected("EMPTY_FRAME", "Empty non-EOS video frame rejected.")
            } else {
                FrameValidationResult.Valid(DecodedVideoFrame(header, plaintext))
            }
        } catch (_: AEADBadTagException) {
            FrameValidationResult.Rejected("AUTH_FAILED", "AES-GCM authentication failed (tampered or wrong session key).")
        } catch (_: Exception) {
            FrameValidationResult.Rejected("DECRYPT_ERROR", "Unable to decrypt video frame.")
        }
    }

    /**
     * Checks whether sender and receiver share compatible protocol version and H.264 codec.
     */
    fun verifyCodecCompatibility(
        senderProtocolVersion: String,
        receiverProtocolVersion: String,
        senderCodecs: List<String>,
        receiverCodecs: List<String>
    ): Pair<Boolean, String> {
        if (senderProtocolVersion != receiverProtocolVersion) {
            return false to "Protocol version mismatch ($senderProtocolVersion vs $receiverProtocolVersion)."
        }
        val common = senderCodecs.map { it.lowercase() }.intersect(receiverCodecs.map { it.lowercase() }.toSet())
        return if ("h264" in common) {
            true to "Compatible (protocol v$senderProtocolVersion, H.264 Annex-B)."
        } else {
            false to "No shared supported video codec (H.264 required)."
        }
    }

    /**
     * Combines MediaCodec csd-0 (SPS) and optional csd-1 (PPS) buffers into one Annex-B payload.
     */
    fun combineCsdBuffers(csd0: ByteArray, csd1: ByteArray?): ByteArray {
        if (csd1 == null || csd1.isEmpty()) return csd0.copyOf()
        val out = ByteArray(csd0.size + csd1.size)
        System.arraycopy(csd0, 0, out, 0, csd0.size)
        System.arraycopy(csd1, 0, out, csd0.size, csd1.size)
        return out
    }
}
