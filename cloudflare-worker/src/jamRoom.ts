// Cloudflare SQLite-backed Durable Object for real-time EcoDot Jam room sync.
// Uses the WebSocket Hibernation API for low cost and instant (<50ms) fan-out.
// Auth is NEVER passed in URL query strings: each socket must send
// {"type":"auth","token":"<firebaseIdToken>"} as its first JSON frame.

import { verifyFirebaseIdToken } from "./auth";

export interface JamEnv {
  FIREBASE_PROJECT_ID: string;
}

interface SocketAttachment {
  uid: string;
  username: string;
  authed: boolean;
  isHost: boolean;
  roomCode: string;
}

interface CachedRoomState {
  code: string;
  hostUid: string;
  hostUsername: string;
  active: boolean;
  memberUids: string[];
  invitedUids: string[];
  kickedUids: string[];
  fetchedAtMs: number;
}

const ROOM_CACHE_TTL_MS = 15_000;

function readStr(fields: Record<string, any>, key: string): string {
  const v = fields?.[key]?.stringValue;
  return typeof v === "string" ? v : "";
}

function readBool(fields: Record<string, any>, key: string): boolean {
  return Boolean(fields?.[key]?.booleanValue);
}

function readStrList(fields: Record<string, any>, key: string): string[] {
  const vals = fields?.[key]?.arrayValue?.values;
  if (!Array.isArray(vals)) return [];
  return vals
    .map((item: any) => (typeof item?.stringValue === "string" ? item.stringValue : ""))
    .filter((s: string) => s.length > 0);
}

async function fetchRoomFromFirestore(
  projectId: string,
  roomCode: string,
  idToken: string
): Promise<CachedRoomState | null> {
  const url = `https://firestore.googleapis.com/v1/projects/${projectId}/databases/(default)/documents/jamSessions/${encodeURIComponent(roomCode)}`;
  const resp = await fetch(url, {
    headers: { Authorization: `Bearer ${idToken}` }
  });
  if (!resp.ok) return null;
  const json = (await resp.json()) as { fields?: Record<string, any> };
  const f = json.fields;
  if (!f) return null;
  return {
    code: readStr(f, "code") || roomCode,
    hostUid: readStr(f, "hostUid"),
    hostUsername: readStr(f, "hostUsername"),
    active: readBool(f, "active"),
    memberUids: readStrList(f, "memberUids"),
    invitedUids: readStrList(f, "invitedUids"),
    kickedUids: readStrList(f, "kickedUids"),
    fetchedAtMs: Date.now()
  };
}

export class JamRoomDO implements DurableObject {
  private readonly ctx: DurableObjectState;
  private readonly env: JamEnv;
  private cachedRoom: CachedRoomState | null = null;

  constructor(ctx: DurableObjectState, env: JamEnv) {
    this.ctx = ctx;
    this.env = env;
  }

  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    const upgradeHeader = request.headers.get("Upgrade");
    if (upgradeHeader && upgradeHeader.toLowerCase() === "websocket") {
      const code = (url.searchParams.get("code") || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
      if (code.length < 6 || code.length > 12) {
        return new Response("Invalid Jam code", { status: 400 });
      }
      const pair = new WebSocketPair();
      const [client, server] = Object.values(pair);
      const attachment: SocketAttachment = {
        uid: "",
        username: "",
        authed: false,
        isHost: false,
        roomCode: code
      };
      this.ctx.acceptWebSocket(server);
      server.serializeAttachment(attachment);
      return new Response(null, { status: 101, webSocket: client });
    }

    // Internal broadcast trigger endpoint (authenticated inside index.ts)
    if (request.method === "POST" && url.pathname === "/broadcast") {
      try {
        const body = (await request.json()) as { event?: Record<string, unknown> };
        if (body?.event) {
          this.broadcast(body.event);
        }
        return new Response(JSON.stringify({ ok: true }), {
          headers: { "Content-Type": "application/json" }
        });
      } catch {
        return new Response("Bad payload", { status: 400 });
      }
    }

    return new Response("Not found", { status: 404 });
  }

  private getAttachment(ws: WebSocket): SocketAttachment | null {
    try {
      return (ws.deserializeAttachment() as SocketAttachment) || null;
    } catch {
      return null;
    }
  }

  private getOnlineUids(): string[] {
    const seen = new Set<string>();
    for (const sock of this.ctx.getWebSockets()) {
      const att = this.getAttachment(sock);
      if (att?.authed && att.uid) {
        seen.add(att.uid);
      }
    }
    return [...seen];
  }

  private safeSend(ws: WebSocket, payload: Record<string, unknown>): void {
    try {
      ws.send(JSON.stringify(payload));
    } catch {
      // Closed or errored socket — ignore
    }
  }

  private broadcast(payload: Record<string, unknown>, excludeWs?: WebSocket): void {
    const encoded = JSON.stringify(payload);
    for (const sock of this.ctx.getWebSockets()) {
      if (excludeWs && sock === excludeWs) continue;
      const att = this.getAttachment(sock);
      if (!att?.authed) continue;
      try {
        sock.send(encoded);
      } catch {
        // Ignore broken sockets
      }
    }
  }

  private broadcastPresence(): void {
    this.broadcast({
      type: "presence",
      onlineUids: this.getOnlineUids(),
      ts: Date.now()
    });
  }

  async webSocketMessage(ws: WebSocket, rawMessage: string | ArrayBuffer): Promise<void> {
    if (typeof rawMessage !== "string" || rawMessage.length > 16_384) {
      return;
    }
    let msg: Record<string, any>;
    try {
      msg = JSON.parse(rawMessage) as Record<string, any>;
    } catch {
      return;
    }

    const type = String(msg.type || "");
    if (type === "ping") {
      this.safeSend(ws, { type: "pong", ts: Date.now() });
      return;
    }

    const att = this.getAttachment(ws);
    if (!att) {
      ws.close(4400, "Missing socket state");
      return;
    }

    // First frame MUST authenticate with a real non-anonymous Firebase ID token.
    if (!att.authed) {
      if (type !== "auth" || typeof msg.token !== "string" || !msg.token) {
        ws.close(4401, "Authentication required");
        return;
      }
      try {
        const user = await verifyFirebaseIdToken(`Bearer ${msg.token}`, this.env.FIREBASE_PROJECT_ID);
        if (user.isAnonymous) {
          ws.close(4403, "Guests cannot join Jam real-time rooms");
          return;
        }
        const room = await fetchRoomFromFirestore(this.env.FIREBASE_PROJECT_ID, att.roomCode, msg.token);
        if (!room || !room.active) {
          ws.close(4404, "Jam session ended or not found");
          return;
        }
        if (room.kickedUids.includes(user.uid)) {
          ws.close(4410, "Removed from Jam by host");
          return;
        }
        const isAllowed =
          room.hostUid === user.uid ||
          room.memberUids.includes(user.uid) ||
          room.invitedUids.includes(user.uid);
        if (!isAllowed) {
          ws.close(4403, "Not a member of this Jam");
          return;
        }
        this.cachedRoom = room;
        const cleanUsername = String(msg.username || "")
          .replace(/[^a-zA-Z0-9_]/g, "")
          .slice(0, 24);
        const nextAtt: SocketAttachment = {
          uid: user.uid,
          username: cleanUsername,
          authed: true,
          isHost: room.hostUid === user.uid,
          roomCode: att.roomCode
        };
        ws.serializeAttachment(nextAtt);
        this.safeSend(ws, {
          type: "auth_ok",
          uid: user.uid,
          isHost: nextAtt.isHost,
          hostUid: room.hostUid,
          onlineUids: this.getOnlineUids(),
          ts: Date.now()
        });
        this.broadcastPresence();
      } catch {
        ws.close(4401, "Invalid or expired token");
      }
      return;
    }

    // Authenticated frame handlers
    if (type === "playback") {
      // Only host broadcasts authoritative playback snapshots
      if (!att.isHost && this.cachedRoom?.hostUid !== att.uid) {
        return;
      }
      this.broadcast(
        {
          type: "playback",
          trackId: String(msg.trackId || "").slice(0, 64),
          trackTitle: String(msg.trackTitle || "").slice(0, 140),
          trackArtist: String(msg.trackArtist || "").slice(0, 140),
          trackAlbum: String(msg.trackAlbum || "").slice(0, 140),
          trackArtUrl: typeof msg.trackArtUrl === "string" && msg.trackArtUrl.startsWith("https://")
            ? msg.trackArtUrl.slice(0, 500)
            : null,
          durationMs: Math.max(0, Math.min(36_000_000, Math.floor(Number(msg.durationMs) || 0))),
          positionMs: Math.max(0, Math.min(36_000_000, Math.floor(Number(msg.positionMs) || 0))),
          isPlaying: Boolean(msg.isPlaying),
          updatedAtMs: Date.now(),
          senderUid: att.uid
        },
        ws
      );
      return;
    }

    if (type === "queue_sync") {
      this.broadcast({
        type: "queue_sync",
        senderUid: att.uid,
        ts: Date.now()
      });
      return;
    }

    if (type === "skip_vote") {
      const votes = Array.isArray(msg.skipVoteUids)
        ? msg.skipVoteUids.filter((u: unknown) => typeof u === "string" && u.length > 0).slice(0, 12)
        : [];
      this.broadcast({
        type: "skip_vote",
        skipVoteUids: votes,
        senderUid: att.uid,
        ts: Date.now()
      });
      return;
    }

    if (type === "room_refresh") {
      this.broadcast({
        type: "room_refresh",
        senderUid: att.uid,
        onlineUids: this.getOnlineUids(),
        ts: Date.now()
      });
      return;
    }

    if (type === "member_kicked") {
      if (!att.isHost && this.cachedRoom?.hostUid !== att.uid) {
        return;
      }
      const targetUid = String(msg.targetUid || "").slice(0, 128);
      if (!targetUid || targetUid === att.uid) return;
      this.broadcast({
        type: "member_kicked",
        targetUid,
        ts: Date.now()
      });
      for (const sock of this.ctx.getWebSockets()) {
        const sAtt = this.getAttachment(sock);
        if (sAtt?.uid === targetUid) {
          try {
            sock.close(4410, "Removed from Jam by host");
          } catch {
            // ignore
          }
        }
      }
      this.broadcastPresence();
      return;
    }

    if (type === "host_transferred") {
      if (!att.isHost && this.cachedRoom?.hostUid !== att.uid) {
        return;
      }
      const newHostUid = String(msg.newHostUid || "").slice(0, 128);
      const newHostUsername = String(msg.newHostUsername || "").replace(/[^a-zA-Z0-9_]/g, "").slice(0, 24);
      if (!newHostUid || newHostUid === att.uid) return;
      // Confirm host change against Firestore using caller's fresh token when supplied
      if (typeof msg.token === "string" && msg.token) {
        const fresh = await fetchRoomFromFirestore(this.env.FIREBASE_PROJECT_ID, att.roomCode, msg.token);
        if (!fresh || fresh.hostUid !== newHostUid) {
          return;
        }
        this.cachedRoom = fresh;
      } else if (Date.now() - (this.cachedRoom?.fetchedAtMs || 0) > ROOM_CACHE_TTL_MS) {
        return;
      } else if (this.cachedRoom) {
        this.cachedRoom = { ...this.cachedRoom, hostUid: newHostUid, hostUsername: newHostUsername };
      }
      for (const sock of this.ctx.getWebSockets()) {
        const sAtt = this.getAttachment(sock);
        if (!sAtt) continue;
        const updated: SocketAttachment = {
          ...sAtt,
          isHost: sAtt.uid === newHostUid
        };
        sock.serializeAttachment(updated);
      }
      this.broadcast({
        type: "host_transferred",
        newHostUid,
        newHostUsername,
        ts: Date.now()
      });
      return;
    }

    if (type === "jam_ended") {
      if (!att.isHost && this.cachedRoom?.hostUid !== att.uid) {
        return;
      }
      this.broadcast({ type: "jam_ended", ts: Date.now() });
      for (const sock of this.ctx.getWebSockets()) {
        try {
          sock.close(1000, "Jam ended by host");
        } catch {
          // ignore
        }
      }
    }
  }

  async webSocketClose(ws: WebSocket): Promise<void> {
    const att = this.getAttachment(ws);
    if (att?.authed) {
      this.broadcastPresence();
    }
  }

  async webSocketError(ws: WebSocket): Promise<void> {
    const att = this.getAttachment(ws);
    if (att?.authed) {
      this.broadcastPresence();
    }
  }
}
