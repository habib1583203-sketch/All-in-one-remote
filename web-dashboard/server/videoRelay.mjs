import crypto from "node:crypto";

export const AVSR_MAGIC = Buffer.from([0x41, 0x56, 0x53, 0x52]); // "AVSR"
export const AVSR_VERSION = 0x01;
export const CODEC_H264_ANNEX_B = 0x01;

export const FLAG_KEYFRAME = 0x01;
export const FLAG_CODEC_CONFIG = 0x02;
export const FLAG_ENCRYPTED_AES_GCM = 0x04;
export const FLAG_END_OF_STREAM = 0x08;

export const HEADER_SIZE = 32;
export const IV_SIZE = 12;
export const GCM_TAG_SIZE = 16;
export const MAX_DIMENSION = 8192;
export const MAX_BODY_BYTES = 2 * 1024 * 1024;
export const MAX_PACKET_BYTES = HEADER_SIZE + IV_SIZE + MAX_BODY_BYTES;
export const PROTOCOL_VERSION = "1.0.0";

const WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";

export function deriveSessionVideoKey(sessionId, hmacSecretBase64) {
  return crypto
    .createHash("sha256")
    .update(`aior-video-v1|${sessionId}|${hmacSecretBase64}`, "utf8")
    .digest();
}

export function computeHmacBase64(canonicalPayload, hmacSecretBase64) {
  return crypto
    .createHmac("sha256", Buffer.from(hmacSecretBase64, "utf8"))
    .update(Buffer.from(canonicalPayload, "utf8"))
    .digest("base64");
}

export function encodeEncryptedFrame({
  sessionKey,
  noncePrefix,
  sequence,
  presentationTimeUs = 0n,
  width = 0,
  height = 0,
  isKeyframe = false,
  isCodecConfig = false,
  isEndOfStream = false,
  plaintextPayload
}) {
  if (sessionKey.length !== 32) throw new Error("AES-256 key must be 32 bytes.");
  if (noncePrefix.length !== 4) throw new Error("Nonce prefix must be 4 bytes.");
  const seqBig = BigInt(sequence);
  if (seqBig <= 0n) throw new Error("Sequence must be > 0.");
  const ptsBig = BigInt(presentationTimeUs);
  if (ptsBig < 0n) throw new Error("presentationTimeUs must be >= 0.");
  const bodyLength = plaintextPayload.length + GCM_TAG_SIZE;
  if (bodyLength > MAX_BODY_BYTES) throw new Error("Frame payload exceeds max size.");

  let flags = FLAG_ENCRYPTED_AES_GCM;
  if (isKeyframe) flags |= FLAG_KEYFRAME;
  if (isCodecConfig) flags |= FLAG_CODEC_CONFIG;
  if (isEndOfStream) flags |= FLAG_END_OF_STREAM;

  const header = Buffer.alloc(HEADER_SIZE);
  AVSR_MAGIC.copy(header, 0);
  header[4] = AVSR_VERSION;
  header[5] = CODEC_H264_ANNEX_B;
  header[6] = flags;
  header[7] = 0x00;
  header.writeBigUInt64BE(seqBig, 8);
  header.writeBigInt64BE(ptsBig, 16);
  header.writeUInt16BE(width, 24);
  header.writeUInt16BE(height, 26);
  header.writeUInt32BE(bodyLength, 28);

  const iv = Buffer.alloc(IV_SIZE);
  noncePrefix.copy(iv, 0, 0, 4);
  iv.writeBigUInt64BE(seqBig, 4);

  const cipher = crypto.createCipheriv("aes-256-gcm", sessionKey, iv);
  cipher.setAAD(header);
  const ct = Buffer.concat([cipher.update(plaintextPayload), cipher.final()]);
  const tag = cipher.getAuthTag();
  return Buffer.concat([header, iv, ct, tag]);
}

export function decodeAndVerifyFrame(packet, sessionKey, lastAcceptedSequence = 0n) {
  if (!Buffer.isBuffer(packet)) return { valid: false, code: "NOT_BUFFER", reason: "Expected binary buffer." };
  if (sessionKey.length !== 32) return { valid: false, code: "INVALID_KEY", reason: "Invalid session key." };
  if (packet.length < HEADER_SIZE + IV_SIZE + GCM_TAG_SIZE) {
    return { valid: false, code: "TRUNCATED", reason: "Packet shorter than minimum AVSR frame." };
  }
  if (packet.length > MAX_PACKET_BYTES) {
    return { valid: false, code: "OVERSIZED", reason: "Packet exceeds maximum allowed frame size." };
  }
  if (!packet.subarray(0, 4).equals(AVSR_MAGIC)) {
    return { valid: false, code: "BAD_MAGIC", reason: "Invalid AVSR magic header." };
  }
  const version = packet[4];
  if (version !== AVSR_VERSION) return { valid: false, code: "UNSUPPORTED_VERSION", reason: "Unsupported version." };
  const codec = packet[5];
  if (codec !== CODEC_H264_ANNEX_B) return { valid: false, code: "UNSUPPORTED_CODEC", reason: "Unsupported codec." };
  const flags = packet[6];
  if (packet[7] !== 0x00) return { valid: false, code: "BAD_HEADER", reason: "Non-zero reserved byte." };
  if ((flags & FLAG_ENCRYPTED_AES_GCM) === 0) {
    return { valid: false, code: "UNENCRYPTED", reason: "Unencrypted video frames are rejected." };
  }

  const sequence = packet.readBigUInt64BE(8);
  if (sequence <= 0n || sequence <= BigInt(lastAcceptedSequence)) {
    return { valid: false, code: "REPLAY_OR_ORDER", reason: "Replay or out-of-order frame rejected." };
  }
  const presentationTimeUs = packet.readBigInt64BE(16);
  if (presentationTimeUs < 0n) return { valid: false, code: "BAD_TIMESTAMP", reason: "Negative timestamp." };
  const width = packet.readUInt16BE(24);
  const height = packet.readUInt16BE(26);
  if (width > MAX_DIMENSION || height > MAX_DIMENSION) {
    return { valid: false, code: "BAD_DIMENSIONS", reason: "Dimensions out of safe bounds." };
  }
  const bodyLength = packet.readUInt32BE(28);
  if (bodyLength < GCM_TAG_SIZE || bodyLength > MAX_BODY_BYTES) {
    return { valid: false, code: "BAD_BODY_LENGTH", reason: "Declared body length out of bounds." };
  }
  const expectedTotal = HEADER_SIZE + IV_SIZE + bodyLength;
  if (packet.length !== expectedTotal) {
    return { valid: false, code: "LENGTH_MISMATCH", reason: "Packet length does not match header." };
  }

  const headerBytes = packet.subarray(0, HEADER_SIZE);
  const iv = packet.subarray(HEADER_SIZE, HEADER_SIZE + IV_SIZE);
  const cipherLen = bodyLength - GCM_TAG_SIZE;
  const ciphertext = packet.subarray(HEADER_SIZE + IV_SIZE, HEADER_SIZE + IV_SIZE + cipherLen);
  const tag = packet.subarray(HEADER_SIZE + IV_SIZE + cipherLen, expectedTotal);

  try {
    const decipher = crypto.createDecipheriv("aes-256-gcm", sessionKey, iv);
    decipher.setAAD(headerBytes);
    decipher.setAuthTag(tag);
    const payload = Buffer.concat([decipher.update(ciphertext), decipher.final()]);
    const isEndOfStream = (flags & FLAG_END_OF_STREAM) !== 0;
    if (payload.length === 0 && !isEndOfStream) {
      return { valid: false, code: "EMPTY_FRAME", reason: "Empty non-EOS frame rejected." };
    }
    return {
      valid: true,
      code: "OK",
      reason: "Authenticated.",
      header: {
        version,
        codec,
        flags,
        sequence,
        presentationTimeUs,
        width,
        height,
        bodyLength,
        isKeyframe: (flags & FLAG_KEYFRAME) !== 0,
        isCodecConfig: (flags & FLAG_CODEC_CONFIG) !== 0,
        isEncrypted: true,
        isEndOfStream
      },
      payload
    };
  } catch {
    return { valid: false, code: "AUTH_FAILED", reason: "AES-GCM tag verification failed." };
  }
}

// ---- Minimal zero-dependency RFC 6455 WebSocket framing helpers ----

function buildWsFrame(opcode, payloadBuf) {
  const len = payloadBuf.length;
  let header;
  if (len < 126) {
    header = Buffer.alloc(2);
    header[0] = 0x80 | opcode;
    header[1] = len;
  } else if (len < 65536) {
    header = Buffer.alloc(4);
    header[0] = 0x80 | opcode;
    header[1] = 126;
    header.writeUInt16BE(len, 2);
  } else {
    header = Buffer.alloc(10);
    header[0] = 0x80 | opcode;
    header[1] = 127;
    header.writeBigUInt64BE(BigInt(len), 2);
  }
  return Buffer.concat([header, payloadBuf]);
}

function sendWsText(socket, text) {
  if (!socket.destroyed) socket.write(buildWsFrame(0x01, Buffer.from(text, "utf8")));
}

function sendWsBinary(socket, buf) {
  if (!socket.destroyed) socket.write(buildWsFrame(0x02, buf));
}

function sendWsClose(socket, code = 1000, reason = "") {
  if (socket.destroyed) return;
  const reasonBuf = Buffer.from(reason.slice(0, 120), "utf8");
  const body = Buffer.alloc(2 + reasonBuf.length);
  body.writeUInt16BE(code, 0);
  reasonBuf.copy(body, 2);
  try {
    socket.end(buildWsFrame(0x08, body));
  } catch {
    socket.destroy();
  }
}

function parseWsFrames(state, onMessage, onError) {
  while (state.buffer.length >= 2) {
    const b0 = state.buffer[0];
    const b1 = state.buffer[1];
    const fin = (b0 & 0x80) !== 0;
    const opcode = b0 & 0x0f;
    const masked = (b1 & 0x80) !== 0;
    let payloadLen = b1 & 0x7f;
    let offset = 2;

    if (payloadLen === 126) {
      if (state.buffer.length < 4) return;
      payloadLen = state.buffer.readUInt16BE(2);
      offset = 4;
    } else if (payloadLen === 127) {
      if (state.buffer.length < 10) return;
      const bigLen = state.buffer.readBigUInt64BE(2);
      if (bigLen > BigInt(MAX_PACKET_BYTES + 1024)) {
        onError(1009, "Frame exceeds maximum allowed size.");
        return;
      }
      payloadLen = Number(bigLen);
      offset = 10;
    }

    if (payloadLen > MAX_PACKET_BYTES + 1024) {
      onError(1009, "Frame exceeds maximum allowed size.");
      return;
    }

    const maskLen = masked ? 4 : 0;
    if (state.buffer.length < offset + maskLen + payloadLen) return;

    const maskKey = masked ? state.buffer.subarray(offset, offset + 4) : null;
    offset += maskLen;
    const rawPayload = Buffer.from(state.buffer.subarray(offset, offset + payloadLen));
    state.buffer = state.buffer.subarray(offset + payloadLen);

    if (maskKey) {
      for (let i = 0; i < rawPayload.length; i++) {
        rawPayload[i] ^= maskKey[i & 3];
      }
    }

    if (opcode === 0x08) {
      onMessage(0x08, rawPayload);
      return;
    }
    if (opcode === 0x09) {
      onMessage(0x09, rawPayload);
      continue;
    }
    if (opcode === 0x0a) continue;

    if (opcode === 0x01 || opcode === 0x02) {
      state.fragOpcode = opcode;
      state.fragChunks = [rawPayload];
      state.fragBytes = rawPayload.length;
    } else if (opcode === 0x00 && state.fragOpcode !== null) {
      state.fragBytes += rawPayload.length;
      if (state.fragBytes > MAX_PACKET_BYTES + 1024) {
        onError(1009, "Fragmented frame too large.");
        return;
      }
      state.fragChunks.push(rawPayload);
    } else {
      onError(1002, "Unexpected WebSocket opcode.");
      return;
    }

    if (fin && state.fragOpcode !== null) {
      const full = state.fragChunks.length === 1 ? state.fragChunks[0] : Buffer.concat(state.fragChunks);
      const completedOp = state.fragOpcode;
      state.fragOpcode = null;
      state.fragChunks = [];
      state.fragBytes = 0;
      onMessage(completedOp, full);
    }
  }
}

/**
 * Authenticated, zero-dependency WebSocket video relay for /v1/video.
 * Validates VIDEO_HELLO HMAC handshake, verifies AES-256-GCM AVSR v1 frames,
 * rejects replays/tampering/oversized frames, and forwards encrypted frames to
 * authorized browser WebCodecs viewers (keeping latest SPS/PPS + keyframe for late join).
 */
export function createVideoRelay({ allowedOrigins, isTlsEnabled = false }) {
  const videoSessions = new Map(); // sessionId -> { sessionId, hmacSecretBase64, videoKey, expiresAt, scopes, senders:Set, viewers:Set, lastSeq, lastConfigPacket, lastKeyframePacket, stats }

  function pruneExpired() {
    const now = Date.now();
    for (const [id, entry] of videoSessions.entries()) {
      if (now > entry.expiresAt) revokeSession(id);
    }
  }

  function createSession({ durationMinutes = 30, scopes = ["screen_share"] } = {}) {
    pruneExpired();
    const sessionId = `vs_${crypto.randomUUID()}`;
    const hmacSecretBase64 = crypto.randomBytes(32).toString("base64");
    const videoKey = deriveSessionVideoKey(sessionId, hmacSecretBase64);
    const expiresAt = Date.now() + Math.min(240, Math.max(5, durationMinutes)) * 60_000;
    const entry = {
      sessionId,
      hmacSecretBase64,
      videoKey,
      expiresAt,
      scopes: new Set(scopes),
      senders: new Set(),
      viewers: new Set(),
      lastSeq: 0n,
      lastConfigPacket: null,
      lastKeyframePacket: null,
      stats: {
        receivedFrames: 0,
        relayedFrames: 0,
        rejectedFrames: 0,
        bytesReceived: 0,
        lastFrameAtUtc: null
      }
    };
    videoSessions.set(sessionId, entry);
    return {
      sessionId,
      hmacSecretBase64,
      expiresAtUtc: new Date(expiresAt).toISOString(),
      scopes: [...entry.scopes],
      videoKeyBase64: videoKey.toString("base64")
    };
  }

  function revokeSession(sessionId) {
    const entry = videoSessions.get(sessionId);
    if (!entry) return false;
    for (const s of entry.senders) sendWsClose(s, 1000, "Session revoked");
    for (const v of entry.viewers) sendWsClose(v, 1000, "Session revoked");
    entry.senders.clear();
    entry.viewers.clear();
    entry.lastConfigPacket = null;
    entry.lastKeyframePacket = null;
    videoSessions.delete(sessionId);
    return true;
  }

  function getStatus() {
    pruneExpired();
    let activeSenders = 0;
    let activeViewers = 0;
    let receivedFrames = 0;
    let relayedFrames = 0;
    let rejectedFrames = 0;
    for (const s of videoSessions.values()) {
      activeSenders += s.senders.size;
      activeViewers += s.viewers.size;
      receivedFrames += s.stats.receivedFrames;
      relayedFrames += s.stats.relayedFrames;
      rejectedFrames += s.stats.rejectedFrames;
    }
    return {
      endpoint: "/v1/video",
      tlsEnabled: Boolean(isTlsEnabled),
      protocol: "AVSR v1 (H.264 Annex-B + AES-256-GCM)",
      activeSessions: videoSessions.size,
      activeSenders,
      activeViewers,
      receivedFrames,
      relayedFrames,
      rejectedFrames
    };
  }

  function verifyHello(rawText) {
    let env;
    try {
      env = JSON.parse(rawText);
    } catch {
      return { ok: false, reason: "Malformed handshake JSON." };
    }
    if (!env || env.type !== "VIDEO_HELLO" || !env.payload || typeof env.signature !== "string") {
      return { ok: false, reason: "Invalid VIDEO_HELLO structure." };
    }
    const { protocolVersion, sessionId, role, codec } = env.payload;
    if (protocolVersion !== PROTOCOL_VERSION) {
      return { ok: false, reason: `Unsupported protocol version '${protocolVersion}'.` };
    }
    if (String(codec || "").toLowerCase() !== "h264") {
      return { ok: false, reason: "Only H.264 codec is supported." };
    }
    if (role !== "sender" && role !== "viewer") {
      return { ok: false, reason: "Role must be 'sender' or 'viewer'." };
    }
    pruneExpired();
    const session = videoSessions.get(sessionId);
    if (!session) {
      return { ok: false, reason: "Video session not found or expired." };
    }
    if (!session.scopes.has("screen_share")) {
      return { ok: false, reason: "Session missing 'screen_share' scope." };
    }
    // Verify HMAC against exact raw JSON object substring (matches Kotlin/C# wire format)
    const rawPayloadJson = JSON.stringify(env.payload);
    const expected = Buffer.from(computeHmacBase64(rawPayloadJson, session.hmacSecretBase64), "utf8");
    const provided = Buffer.from(env.signature, "utf8");
    if (expected.length !== provided.length || !crypto.timingSafeEqual(expected, provided)) {
      return { ok: false, reason: "Handshake HMAC authentication failed." };
    }
    return { ok: true, reason: "Authenticated.", session, role };
  }

  function attachToServer(server) {
    server.on("upgrade", (req, socket, head) => {
      const url = new URL(req.url ?? "/", "http://127.0.0.1");
      if (url.pathname !== "/v1/video") {
        socket.write("HTTP/1.1 404 Not Found\r\n\r\n");
        socket.destroy();
        return;
      }
      const origin = req.headers.origin;
      if (origin && !allowedOrigins.has(origin)) {
        socket.write("HTTP/1.1 403 Forbidden\r\n\r\n");
        socket.destroy();
        return;
      }
      const wsKey = req.headers["sec-websocket-key"];
      if (!wsKey) {
        socket.write("HTTP/1.1 400 Bad Request\r\n\r\n");
        socket.destroy();
        return;
      }
      const acceptKey = crypto
        .createHash("sha1")
        .update(wsKey + WS_GUID)
        .digest("base64");
      socket.write(
        "HTTP/1.1 101 Switching Protocols\r\n" +
        "Upgrade: websocket\r\n" +
        "Connection: Upgrade\r\n" +
        `Sec-WebSocket-Accept: ${acceptKey}\r\n\r\n`
      );

      let activeSession = null;
      let peerRole = null;
      const wsState = { buffer: head?.length ? Buffer.from(head) : Buffer.alloc(0), fragOpcode: null, fragChunks: [], fragBytes: 0 };

      const cleanup = () => {
        if (!activeSession) return;
        if (peerRole === "sender") activeSession.senders.delete(socket);
        if (peerRole === "viewer") activeSession.viewers.delete(socket);
        activeSession = null;
      };

      const processBuffer = () => {
        parseWsFrames(
          wsState,
          (opcode, payload) => {
            if (opcode === 0x08) {
              sendWsClose(socket, 1000, "bye");
              cleanup();
              return;
            }
            if (opcode === 0x09) {
              if (!socket.destroyed) socket.write(buildWsFrame(0x0a, payload));
              return;
            }
            if (opcode === 0x01) {
              const res = verifyHello(payload.toString("utf8"));
              sendWsText(socket, JSON.stringify({
                type: "VIDEO_ACK",
                accepted: res.ok,
                reason: res.reason
              }));
              if (!res.ok) {
                sendWsClose(socket, 1008, res.reason);
                return;
              }
              activeSession = res.session;
              peerRole = res.role;
              if (peerRole === "sender") {
                activeSession.senders.add(socket);
              } else {
                activeSession.viewers.add(socket);
                if (activeSession.lastConfigPacket) sendWsBinary(socket, activeSession.lastConfigPacket);
                if (activeSession.lastKeyframePacket) sendWsBinary(socket, activeSession.lastKeyframePacket);
              }
              return;
            }
            if (opcode === 0x02) {
              if (!activeSession || peerRole !== "sender") {
                sendWsClose(socket, 1008, "Authenticate as authorized sender first.");
                return;
              }
              const check = decodeAndVerifyFrame(payload, activeSession.videoKey, activeSession.lastSeq);
              if (!check.valid) {
                activeSession.stats.rejectedFrames += 1;
                return;
              }
              activeSession.lastSeq = check.header.sequence;
              activeSession.stats.receivedFrames += 1;
              activeSession.stats.bytesReceived += payload.length;
              activeSession.stats.lastFrameAtUtc = new Date().toISOString();
              if (check.header.isCodecConfig) activeSession.lastConfigPacket = payload;
              if (check.header.isKeyframe) activeSession.lastKeyframePacket = payload;

              for (const viewer of activeSession.viewers) {
                if (!viewer.destroyed) {
                  sendWsBinary(viewer, payload);
                  activeSession.stats.relayedFrames += 1;
                }
              }
              if (check.header.isEndOfStream) {
                activeSession.lastConfigPacket = null;
                activeSession.lastKeyframePacket = null;
              }
            }
          },
          (closeCode, reason) => {
            sendWsClose(socket, closeCode, reason);
            cleanup();
          }
        );
      };

      socket.on("data", (chunk) => {
        wsState.buffer = wsState.buffer.length === 0 ? chunk : Buffer.concat([wsState.buffer, chunk]);
        processBuffer();
      });
      socket.on("close", cleanup);
      socket.on("error", cleanup);
      if (wsState.buffer.length > 0) processBuffer();
    });
  }

  return { createSession, revokeSession, getStatus, attachToServer };
}
