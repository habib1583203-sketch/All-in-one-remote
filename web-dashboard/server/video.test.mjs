import test from "node:test";
import assert from "node:assert/strict";
import crypto from "node:crypto";
import net from "node:net";
import { createDashboardServer } from "./index.mjs";
import {
  computeHmacBase64,
  decodeAndVerifyFrame,
  deriveSessionVideoKey,
  encodeEncryptedFrame,
  FLAG_ENCRYPTED_AES_GCM
} from "./videoRelay.mjs";

function openRawWsClient(port, path = "/v1/video") {
  return new Promise((resolve, reject) => {
    const key = crypto.randomBytes(16).toString("base64");
    const socket = net.createConnection(port, "127.0.0.1", () => {
      socket.write(
        `GET ${path} HTTP/1.1\r\n` +
        `Host: 127.0.0.1:${port}\r\n` +
        "Upgrade: websocket\r\n" +
        "Connection: Upgrade\r\n" +
        `Sec-WebSocket-Key: ${key}\r\n` +
        "Sec-WebSocket-Version: 13\r\n\r\n"
      );
    });
    let buf = Buffer.alloc(0);
    let upgraded = false;
    const listeners = [];

    const drainFrames = () => {
      while (buf.length >= 2) {
        const opcode = buf[0] & 0x0f;
        let len = buf[1] & 0x7f;
        let off = 2;
        if (len === 126) {
          if (buf.length < 4) return;
          len = buf.readUInt16BE(2);
          off = 4;
        } else if (len === 127) {
          if (buf.length < 10) return;
          len = Number(buf.readBigUInt64BE(2));
          off = 10;
        }
        if (buf.length < off + len) return;
        const payload = Buffer.from(buf.subarray(off, off + len));
        buf = buf.subarray(off + len);
        for (const fn of [...listeners]) fn(opcode, payload);
      }
    };

    const sendMasked = (opcode, payload) => {
      const mask = crypto.randomBytes(4);
      const body = Buffer.from(payload);
      for (let i = 0; i < body.length; i++) body[i] ^= mask[i & 3];
      let head;
      if (body.length < 126) {
        head = Buffer.alloc(2);
        head[0] = 0x80 | opcode;
        head[1] = 0x80 | body.length;
      } else if (body.length < 65536) {
        head = Buffer.alloc(4);
        head[0] = 0x80 | opcode;
        head[1] = 0x80 | 126;
        head.writeUInt16BE(body.length, 2);
      } else {
        head = Buffer.alloc(10);
        head[0] = 0x80 | opcode;
        head[1] = 0x80 | 127;
        head.writeBigUInt64BE(BigInt(body.length), 2);
      }
      socket.write(Buffer.concat([head, mask, body]));
    };

    const nextMessage = (timeoutMs = 2000) =>
      new Promise((res, rej) => {
        const timer = setTimeout(() => rej(new Error("WS message timeout")), timeoutMs);
        const handler = (op, data) => {
          clearTimeout(timer);
          const idx = listeners.indexOf(handler);
          if (idx >= 0) listeners.splice(idx, 1);
          res({ opcode: op, data });
        };
        listeners.push(handler);
      });

    socket.on("data", (chunk) => {
      buf = Buffer.concat([buf, chunk]);
      if (!upgraded) {
        const idx = buf.indexOf("\r\n\r\n");
        if (idx === -1) return;
        const header = buf.subarray(0, idx).toString("utf8");
        buf = buf.subarray(idx + 4);
        if (!header.includes("101 Switching Protocols")) {
          socket.destroy();
          return reject(new Error(`Upgrade rejected: ${header.split("\r\n")[0]}`));
        }
        upgraded = true;
        resolve({
          socket,
          sendText: (t) => sendMasked(0x01, Buffer.from(t, "utf8")),
          sendBinary: (b) => sendMasked(0x02, b),
          nextMessage,
          close: () => socket.end()
        });
      }
      drainFrames();
    });
    socket.on("error", reject);
  });
}

test("AVSR v1 encrypt/decrypt enforces AAD, replay, key isolation, and encryption flag", () => {
  const key = deriveSessionVideoKey("sess-node-1", "test-secret-base64");
  const prefix = Buffer.from([0x01, 0x02, 0x03, 0x04]);
  const payload = Buffer.from([0x00, 0x00, 0x00, 0x01, 0x65, 0x88, 0x84]);

  const pkt = encodeEncryptedFrame({
    sessionKey: key,
    noncePrefix: prefix,
    sequence: 1,
    presentationTimeUs: 33333,
    width: 1280,
    height: 720,
    isKeyframe: true,
    plaintextPayload: payload
  });

  const ok = decodeAndVerifyFrame(pkt, key, 0);
  assert.equal(ok.valid, true);
  assert.equal(ok.header.isKeyframe, true);
  assert.equal(ok.header.width, 1280);
  assert.ok(ok.payload.equals(payload));

  // Replay rejected
  assert.equal(decodeAndVerifyFrame(pkt, key, 1).code, "REPLAY_OR_ORDER");

  // Tampered header (AAD) rejected with valid dimensions
  const tamperedHeader = Buffer.from(pkt);
  tamperedHeader[25] ^= 0x01;
  assert.equal(decodeAndVerifyFrame(tamperedHeader, key, 0).code, "AUTH_FAILED");

  // Wrong key rejected
  const wrongKey = deriveSessionVideoKey("sess-other", "other-secret");
  assert.equal(decodeAndVerifyFrame(pkt, wrongKey, 0).code, "AUTH_FAILED");

  // Unencrypted flag rejected
  const unencrypted = Buffer.from(pkt);
  unencrypted[6] &= ~FLAG_ENCRYPTED_AES_GCM;
  assert.equal(decodeAndVerifyFrame(unencrypted, key, 0).code, "UNENCRYPTED");
});

test("video relay authenticates sender/viewer, rejects unauthorized peers, relays frames, and revokes cleanly", async () => {
  const server = createDashboardServer({ adminPasscode: "VideoVault#2026" });
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  const port = server.address().port;
  const baseUrl = `http://127.0.0.1:${port}`;

  try {
    // 1. Login and create authenticated video session
    const login = await fetch(`${baseUrl}/api/auth/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ passcode: "VideoVault#2026" })
    });
    const { token } = await login.json();
    const authHeaders = { Authorization: `Bearer ${token}`, "Content-Type": "application/json" };

    const sesRes = await fetch(`${baseUrl}/api/video/sessions`, {
      method: "POST",
      headers: authHeaders,
      body: JSON.stringify({ durationMinutes: 15 })
    });
    assert.equal(sesRes.status, 201);
    const session = await sesRes.json();

    // 2. Reject unauthenticated/bad-HMAC sender
    const attacker = await openRawWsClient(port);
    const badHello = {
      type: "VIDEO_HELLO",
      payload: {
        protocolVersion: "1.0.0",
        sessionId: session.sessionId,
        role: "sender",
        nonce: "n-bad",
        codec: "h264"
      },
      signature: "ZmFrZQ=="
    };
    attacker.sendText(JSON.stringify(badHello));
    const badAck = JSON.parse((await attacker.nextMessage()).data.toString("utf8"));
    assert.equal(badAck.accepted, false);
    attacker.close();

    // 3. Connect authorized sender and authorized browser viewer
    const buildHello = (role) => {
      const payload = {
        protocolVersion: "1.0.0",
        sessionId: session.sessionId,
        role,
        nonce: crypto.randomUUID(),
        codec: "h264"
      };
      const signature = computeHmacBase64(JSON.stringify(payload), session.hmacSecretBase64);
      return JSON.stringify({ type: "VIDEO_HELLO", payload, signature });
    };

    const sender = await openRawWsClient(port);
    sender.sendText(buildHello("sender"));
    assert.equal(JSON.parse((await sender.nextMessage()).data.toString("utf8")).accepted, true);

    const viewer = await openRawWsClient(port);
    viewer.sendText(buildHello("viewer"));
    assert.equal(JSON.parse((await viewer.nextMessage()).data.toString("utf8")).accepted, true);

    // 4. Send valid encrypted keyframe -> viewer receives exact binary packet
    const key = Buffer.from(session.videoKeyBase64, "base64");
    const prefix = crypto.randomBytes(4);
    const keyframeBytes = Buffer.from([0x00, 0x00, 0x00, 0x01, 0x65, 0xAA, 0xBB]);
    const validPacket = encodeEncryptedFrame({
      sessionKey: key,
      noncePrefix: prefix,
      sequence: 1,
      presentationTimeUs: 16667,
      width: 1280,
      height: 720,
      isKeyframe: true,
      plaintextPayload: keyframeBytes
    });

    const viewerGotFrame = viewer.nextMessage();
    sender.sendBinary(validPacket);
    const relayed = await viewerGotFrame;
    assert.equal(relayed.opcode, 0x02);
    assert.ok(relayed.data.equals(validPacket));

    // 5. Send tampered/replayed packet -> rejected and counted
    const tampered = Buffer.from(validPacket);
    tampered[tampered.length - 1] ^= 0xff;
    sender.sendBinary(tampered);
    sender.sendBinary(validPacket); // replay
    await new Promise((r) => setTimeout(r, 80));

    const stRes = await (await fetch(`${baseUrl}/api/video/status`, { headers: authHeaders })).json();
    assert.equal(stRes.receivedFrames, 1);
    assert.equal(stRes.relayedFrames, 1);
    assert.equal(stRes.rejectedFrames, 2);

    // 6. Revoke session closes cleanly
    const revRes = await fetch(`${baseUrl}/api/video/sessions/${encodeURIComponent(session.sessionId)}`, {
      method: "DELETE",
      headers: authHeaders
    });
    assert.equal(revRes.status, 200);
    sender.close();
    viewer.close();
  } finally {
    server.close();
  }
});
