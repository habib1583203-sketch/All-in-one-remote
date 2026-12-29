import React, { useEffect, useRef, useState } from "react";

interface VideoStatusSnapshot {
  endpoint: string;
  tlsEnabled: boolean;
  protocol: string;
  activeSessions: number;
  activeSenders: number;
  activeViewers: number;
  receivedFrames: number;
  relayedFrames: number;
  rejectedFrames: number;
}

interface VideoSessionCreds {
  sessionId: string;
  hmacSecretBase64: string;
  expiresAtUtc: string;
  videoKeyBase64: string;
}

const AVSR_MAGIC = [0x41, 0x56, 0x53, 0x52];
const HEADER_SIZE = 32;
const IV_SIZE = 12;
const GCM_TAG_SIZE = 16;
const FLAG_KEYFRAME = 0x01;
const FLAG_CODEC_CONFIG = 0x02;
const FLAG_ENCRYPTED_AES_GCM = 0x04;
const FLAG_END_OF_STREAM = 0x08;

function base64ToBytes(b64: string): Uint8Array {
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

function bytesToBase64(bytes: ArrayBuffer): string {
  const arr = new Uint8Array(bytes);
  let bin = "";
  for (let i = 0; i < arr.length; i++) bin += String.fromCharCode(arr[i]);
  return btoa(bin);
}

/**
 * Real browser H.264 screen video receiver powered by:
 *   - WebSocket (/v1/video) over TLS (wss://) or loopback dev context
 *   - Web Crypto API (SubtleCrypto AES-GCM) matching AVSR v1 byte layout
 *   - WebCodecs VideoDecoder (avc1.42E01E / Annex-B) rendered onto <canvas>
 *
 * Shows honest compatibility errors when WebCodecs or secure context is missing.
 * Never simulates fake video frames or fake connected states.
 */
export function VideoReceiverPanel({
  authFetch
}: {
  authFetch: (path: string, init?: RequestInit) => Promise<Response>;
}) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const wsRef = useRef<WebSocket | null>(null);
  const decoderRef = useRef<VideoDecoder | null>(null);
  const lastSeqRef = useRef<bigint>(0n);
  const awaitingKeyframeRef = useRef<boolean>(true);
  const codecConfiguredRef = useRef<boolean>(false);

  const [status, setStatus] = useState<VideoStatusSnapshot | null>(null);
  const [session, setSession] = useState<VideoSessionCreds | null>(null);
  const [playbackState, setPlaybackState] = useState<
    "IDLE" | "CONNECTING" | "WAITING_KEYFRAME" | "PLAYING" | "ERROR"
  >("IDLE");
  const [note, setNote] = useState<string>(
    "Create an authenticated session to connect an authorized Android H.264 sender."
  );
  const [webCodecsSupported, setWebCodecsSupported] = useState<boolean>(false);
  const [isSecureCtx, setIsSecureCtx] = useState<boolean>(false);
  const [rxCount, setRxCount] = useState(0);
  const [decodedCount, setDecodedCount] = useState(0);
  const [rejectedCount, setRejectedCount] = useState(0);

  useEffect(() => {
    const secure = window.isSecureContext;
    setIsSecureCtx(secure);
    const hasDecoder = typeof window !== "undefined" && "VideoDecoder" in window;
    if (!hasDecoder) {
      setWebCodecsSupported(false);
      return;
    }
    VideoDecoder.isConfigSupported({ codec: "avc1.42E01E" })
      .then((res) => setWebCodecsSupported(Boolean(res.supported)))
      .catch(() => setWebCodecsSupported(false));
  }, []);

  const refreshStatus = async () => {
    try {
      const res = await authFetch("/api/video/status");
      if (res.ok) setStatus(await res.json());
    } catch {
      // handled by parent
    }
  };

  useEffect(() => {
    refreshStatus();
    return () => {
      disconnectViewer();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  function disconnectViewer() {
    if (wsRef.current) {
      try { wsRef.current.close(1000, "viewer closed"); } catch { /* ignore */ }
      wsRef.current = null;
    }
    if (decoderRef.current) {
      try { decoderRef.current.close(); } catch { /* ignore */ }
      decoderRef.current = null;
    }
    codecConfiguredRef.current = false;
    awaitingKeyframeRef.current = true;
    lastSeqRef.current = 0n;
    setPlaybackState("IDLE");
  }

  async function handleCreateSession() {
    try {
      const res = await authFetch("/api/video/sessions", {
        method: "POST",
        body: JSON.stringify({ durationMinutes: 30 })
      });
      if (!res.ok) {
        setNote("Failed to create video session.");
        return;
      }
      const created: VideoSessionCreds = await res.json();
      setSession(created);
      setNote("Session created in memory. Share session ID securely with your paired Android sender.");
      refreshStatus();
    } catch {
      setNote("Unable to reach video relay API.");
    }
  }

  async function handleRevokeSession() {
    if (!session) return;
    disconnectViewer();
    await authFetch(`/api/video/sessions/${encodeURIComponent(session.sessionId)}`, {
      method: "DELETE"
    }).catch(() => {});
    setSession(null);
    setNote("Video session revoked and all sockets disconnected.");
    refreshStatus();
  }

  async function handleConnectViewer() {
    if (!session) return;
    if (!isSecureCtx) {
      setPlaybackState("ERROR");
      setNote("Blocked: Browser WebCodecs + Web Crypto require HTTPS (or localhost loopback).");
      return;
    }
    if (!webCodecsSupported) {
      setPlaybackState("ERROR");
      setNote("This browser does not support WebCodecs H.264 decoding (avc1.42E01E).");
      return;
    }

    disconnectViewer();
    setPlaybackState("CONNECTING");
    setRxCount(0);
    setDecodedCount(0);
    setRejectedCount(0);

    const keyBytes = base64ToBytes(session.videoKeyBase64);
    const cryptoKey = await crypto.subtle.importKey(
      "raw",
      keyBytes,
      { name: "AES-GCM" },
      false,
      ["decrypt"]
    );

    const decoder = new VideoDecoder({
      output: (frame) => {
        const canvas = canvasRef.current;
        if (canvas) {
          if (canvas.width !== frame.displayWidth || canvas.height !== frame.displayHeight) {
            canvas.width = frame.displayWidth;
            canvas.height = frame.displayHeight;
          }
          const ctx = canvas.getContext("2d");
          ctx?.drawImage(frame, 0, 0, canvas.width, canvas.height);
        }
        frame.close();
        setDecodedCount((c) => c + 1);
        setPlaybackState("PLAYING");
      },
      error: (err) => {
        setPlaybackState("ERROR");
        setNote(`WebCodecs decoder error: ${err.message}`);
      }
    });
    decoderRef.current = decoder;

    const wsProto = window.location.protocol === "https:" ? "wss:" : "ws:";
    const wsUrl = `${wsProto}//${window.location.host}/v1/video`;
    const ws = new WebSocket(wsUrl);
    ws.binaryType = "arraybuffer";
    wsRef.current = ws;

    ws.onopen = async () => {
      const payloadObj = {
        protocolVersion: "1.0.0",
        sessionId: session.sessionId,
        role: "viewer",
        nonce: crypto.randomUUID(),
        codec: "h264"
      };
      const rawPayload = JSON.stringify(payloadObj);
      const hmacKey = await crypto.subtle.importKey(
        "raw",
        new TextEncoder().encode(session.hmacSecretBase64),
        { name: "HMAC", hash: "SHA-256" },
        false,
        ["sign"]
      );
      const sigBuf = await crypto.subtle.sign("HMAC", hmacKey, new TextEncoder().encode(rawPayload));
      ws.send(JSON.stringify({
        type: "VIDEO_HELLO",
        payload: payloadObj,
        signature: bytesToBase64(sigBuf)
      }));
    };

    ws.onmessage = async (event) => {
      if (typeof event.data === "string") {
        try {
          const ack = JSON.parse(event.data);
          if (ack.type === "VIDEO_ACK") {
            if (ack.accepted) {
              setPlaybackState("WAITING_KEYFRAME");
              setNote("Authenticated on /v1/video. Waiting for an authorized H.264 sender keyframe…");
            } else {
              setPlaybackState("ERROR");
              setNote(`Relay rejected viewer: ${ack.reason}`);
              disconnectViewer();
            }
          }
        } catch {
          // ignore malformed control text
        }
        return;
      }

      const buf = new Uint8Array(event.data as ArrayBuffer);
      if (buf.length < HEADER_SIZE + IV_SIZE + GCM_TAG_SIZE) {
        setRejectedCount((c) => c + 1);
        return;
      }
      if (
        buf[0] !== AVSR_MAGIC[0] ||
        buf[1] !== AVSR_MAGIC[1] ||
        buf[2] !== AVSR_MAGIC[2] ||
        buf[3] !== AVSR_MAGIC[3]
      ) {
        setRejectedCount((c) => c + 1);
        return;
      }
      const view = new DataView(buf.buffer, buf.byteOffset, buf.byteLength);
      const flags = buf[6];
      if ((flags & FLAG_ENCRYPTED_AES_GCM) === 0) {
        setRejectedCount((c) => c + 1);
        return;
      }
      const seq = view.getBigUint64(8, false);
      if (seq <= lastSeqRef.current) {
        setRejectedCount((c) => c + 1);
        return;
      }
      const ptsUs = Number(view.getBigInt64(16, false));
      const width = view.getUint16(24, false);
      const height = view.getUint16(26, false);
      const header = buf.subarray(0, HEADER_SIZE);
      const iv = buf.subarray(HEADER_SIZE, HEADER_SIZE + IV_SIZE);
      const ct = buf.subarray(HEADER_SIZE + IV_SIZE);

      try {
        const plain = new Uint8Array(
          await crypto.subtle.decrypt(
            { name: "AES-GCM", iv, additionalData: header },
            cryptoKey,
            ct
          )
        );
        lastSeqRef.current = seq;
        setRxCount((c) => c + 1);

        if ((flags & FLAG_END_OF_STREAM) !== 0) {
          awaitingKeyframeRef.current = true;
          setPlaybackState("WAITING_KEYFRAME");
          setNote("Sender ended screen share cleanly.");
          return;
        }
        if ((flags & FLAG_CODEC_CONFIG) !== 0) {
          decoder.configure({
            codec: "avc1.42E01E",
            codedWidth: width || undefined,
            codedHeight: height || undefined,
            optimizeForLatency: true
          });
          codecConfiguredRef.current = true;
          return;
        }
        const isKey = (flags & FLAG_KEYFRAME) !== 0;
        if (awaitingKeyframeRef.current && !isKey) return;
        if (!codecConfiguredRef.current && isKey) {
          decoder.configure({
            codec: "avc1.42E01E",
            codedWidth: width || 1280,
            codedHeight: height || 720,
            optimizeForLatency: true
          });
          codecConfiguredRef.current = true;
        }
        if (isKey) awaitingKeyframeRef.current = false;

        decoder.decode(
          new EncodedVideoChunk({
            type: isKey ? "key" : "delta",
            timestamp: ptsUs,
            data: plain
          })
        );
      } catch {
        setRejectedCount((c) => c + 1);
      }
    };

    ws.onerror = () => {
      setPlaybackState("ERROR");
      setNote("WebSocket connection failed. Verify TLS certificate and /v1/video server status.");
    };

    ws.onclose = () => {
      if (wsRef.current === ws) {
        wsRef.current = null;
        setPlaybackState((s) => (s === "ERROR" ? s : "IDLE"));
      }
    };
  }

  return (
    <section className="stack">
      <article className="card gold-edge">
        <div style={{ display: "flex", justifyContent: "space-between", flexWrap: "wrap", gap: 8 }}>
          <div>
            <h3>Browser Live Screen Receiver (AVSR v1 • WebCodecs)</h3>
            <p className="muted" style={{ marginTop: 4 }}>{note}</p>
          </div>
          <div style={{ display: "flex", gap: 6, flexWrap: "wrap", alignItems: "center" }}>
            <span className={`status-chip${playbackState === "PLAYING" ? " emerald" : playbackState === "ERROR" ? "" : " amber"}`}>
              {playbackState}
            </span>
            <span className={`status-chip${isSecureCtx ? " emerald" : " amber"}`}>
              {isSecureCtx ? "Secure Context" : "HTTPS Required"}
            </span>
            <span className={`status-chip${webCodecsSupported ? " emerald" : " amber"}`}>
              {webCodecsSupported ? "WebCodecs H.264 Ready" : "WebCodecs Unsupported"}
            </span>
          </div>
        </div>

        <div className="card-actions" style={{ marginTop: 12 }}>
          {!session ? (
            <button type="button" onClick={handleCreateSession} className="btn btn-gold">
              Create Video Session
            </button>
          ) : (
            <>
              <button
                type="button"
                onClick={handleConnectViewer}
                disabled={playbackState === "CONNECTING" || playbackState === "WAITING_KEYFRAME" || playbackState === "PLAYING"}
                className="btn btn-gold"
              >
                Connect Live Viewer
              </button>
              <button type="button" onClick={disconnectViewer} className="btn btn-outline">
                Stop Viewer
              </button>
              <button type="button" onClick={handleRevokeSession} className="btn btn-danger">
                Revoke Session
              </button>
            </>
          )}
          <button type="button" onClick={refreshStatus} className="btn btn-outline">
            Refresh Relay Status
          </button>
        </div>

        {session && (
          <div className="muted" style={{ marginTop: 10, fontFamily: "monospace", fontSize: 12 }}>
            Session ID: {session.sessionId} • Expires: {session.expiresAtUtc} (HMAC secret kept in RAM only)
          </div>
        )}
      </article>

      <article className="card">
        <h3>Live H.264 Canvas Output</h3>
        <div
          style={{
            background: "#0a0a0c",
            borderRadius: 12,
            border: "1px solid rgba(212, 175, 55, 0.28)",
            minHeight: 260,
            display: "flex",
            alignItems: "center",
            justifyContent: "center",
            position: "relative",
            overflow: "hidden"
          }}
        >
          <canvas
            ref={canvasRef}
            style={{
              width: "100%",
              maxHeight: 540,
              objectFit: "contain",
              display: playbackState === "PLAYING" ? "block" : "none"
            }}
          />
          {playbackState !== "PLAYING" && (
            <p className="muted" style={{ padding: 24, textAlign: "center" }}>
              No live frames rendered yet. Real video appears here only after an authenticated H.264 sender connects and transmits a keyframe.
            </p>
          )}
        </div>
        <div className="card-actions" style={{ marginTop: 12 }}>
          <span className="status-chip">Rx Frames: {rxCount}</span>
          <span className="status-chip">Decoded: {decodedCount}</span>
          <span className="status-chip">Rejected: {rejectedCount}</span>
          <span className="status-chip">Relay TLS: {status?.tlsEnabled ? "Enabled" : "Not configured (dev loopback)"}</span>
        </div>
      </article>

      <article className="card">
        <h3>Honest Compatibility Requirements</h3>
        <p className="muted">
          • Live LAN browser streaming requires running the server with <code>TLS_CERT_PATH</code> and <code>TLS_KEY_PATH</code> so connections use <code>https://</code> and <code>wss://</code>.
        </p>
        <p className="muted">
          • Browser decoding relies on native <strong>WebCodecs VideoDecoder (avc1.42E01E)</strong>, supported in modern Chromium/Edge/Safari builds; older browsers without WebCodecs display an explicit unsupported notice.
        </p>
      </article>
    </section>
  );
}
