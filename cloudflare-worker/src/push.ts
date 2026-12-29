// Free-tier FCM HTTP v1 push sender running inside Cloudflare Workers using Web Crypto.
// Requires optional Wrangler secret `FCM_SERVICE_ACCOUNT_JSON` (Firebase Admin service account JSON).
// Strictly verifies caller Firebase ID token AND Firestore relationship/membership before sending.

import type { VerifiedFirebaseUser } from "./auth";

export interface PushEnv {
  OTP_STORE: KVNamespace;
  FIREBASE_PROJECT_ID: string;
  FCM_SERVICE_ACCOUNT_JSON?: string;
}

interface ServiceAccount {
  client_email: string;
  private_key: string;
  project_id?: string;
  token_uri?: string;
}

interface OAuthCache {
  token: string;
  expiresAtMs: number;
}

let oauthCache: OAuthCache | null = null;

export function hasFcmProvider(env: PushEnv): boolean {
  return Boolean(env.FCM_SERVICE_ACCOUNT_JSON?.trim());
}

function toBase64Url(input: Uint8Array | string): string {
  const bytes = typeof input === "string" ? new TextEncoder().encode(input) : input;
  let binary = "";
  bytes.forEach((b) => {
    binary += String.fromCharCode(b);
  });
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function pemToArrayBuffer(pem: string): ArrayBuffer {
  const cleaned = pem
    .replace(/-----BEGIN PRIVATE KEY-----/g, "")
    .replace(/-----END PRIVATE KEY-----/g, "")
    .replace(/\s+/g, "");
  const binary = atob(cleaned);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes.buffer;
}

async function getGoogleOAuthToken(sa: ServiceAccount): Promise<string> {
  if (oauthCache && Date.now() < oauthCache.expiresAtMs - 60_000) {
    return oauthCache.token;
  }
  const nowSec = Math.floor(Date.now() / 1000);
  const tokenUri = sa.token_uri || "https://oauth2.googleapis.com/token";
  const header = toBase64Url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claim = toBase64Url(
    JSON.stringify({
      iss: sa.client_email,
      scope: "https://www.googleapis.com/auth/firebase.messaging https://www.googleapis.com/auth/datastore",
      aud: tokenUri,
      iat: nowSec,
      exp: nowSec + 3600
    })
  );
  const unsigned = `${header}.${claim}`;
  const cryptoKey = await crypto.subtle.importKey(
    "pkcs8",
    pemToArrayBuffer(sa.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", cryptoKey, new TextEncoder().encode(unsigned)));
  const assertion = `${unsigned}.${toBase64Url(sig)}`;

  const resp = await fetch(tokenUri, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion
    })
  });
  if (!resp.ok) {
    throw new Error("OAuth token exchange failed.");
  }
  const data = (await resp.json()) as { access_token: string; expires_in: number };
  oauthCache = {
    token: data.access_token,
    expiresAtMs: Date.now() + (data.expires_in || 3600) * 1000
  };
  return data.access_token;
}

function pairIdFor(uidA: string, uidB: string): string {
  return uidA <= uidB ? `${uidA}_${uidB}` : `${uidB}_${uidA}`;
}

function readStr(fields: Record<string, any> | undefined, key: string): string {
  const v = fields?.[key]?.stringValue;
  return typeof v === "string" ? v : "";
}

function readStrList(fields: Record<string, any> | undefined, key: string): string[] {
  const vals = fields?.[key]?.arrayValue?.values;
  if (!Array.isArray(vals)) return [];
  return vals
    .map((item: any) => (typeof item?.stringValue === "string" ? item.stringValue : ""))
    .filter((s: string) => s.length > 0);
}

async function fsGet(projectId: string, oauthToken: string, docPath: string): Promise<Record<string, any> | null> {
  const url = `https://firestore.googleapis.com/v1/projects/${projectId}/databases/(default)/documents/${docPath}`;
  const resp = await fetch(url, { headers: { Authorization: `Bearer ${oauthToken}` } });
  if (!resp.ok) return null;
  const json = (await resp.json()) as { fields?: Record<string, any> };
  return json.fields || null;
}

async function fsListTokens(
  projectId: string,
  oauthToken: string,
  targetUid: string
): Promise<Array<{ docName: string; token: string }>> {
  const url = `https://firestore.googleapis.com/v1/projects/${projectId}/databases/(default)/documents/users/${encodeURIComponent(targetUid)}/fcmTokens?pageSize=10`;
  const resp = await fetch(url, { headers: { Authorization: `Bearer ${oauthToken}` } });
  if (!resp.ok) return [];
  const json = (await resp.json()) as { documents?: Array<{ name: string; fields?: Record<string, any> }> };
  return (json.documents || [])
    .map((d) => ({ docName: d.name, token: readStr(d.fields, "token") }))
    .filter((item) => item.token.length >= 20);
}

async function fsDeleteDocByName(oauthToken: string, docName: string): Promise<void> {
  await fetch(`https://firestore.googleapis.com/v1/${docName}`, {
    method: "DELETE",
    headers: { Authorization: `Bearer ${oauthToken}` }
  }).catch(() => {});
}

export interface PushRequestBody {
  kind?: "friend_request" | "jam_invite" | "friend_online";
  targetUid?: string;
  senderUsername?: string;
  roomCode?: string;
  trackTitle?: string;
  vibeText?: string;
}

export async function handlePushNotify(
  env: PushEnv,
  caller: VerifiedFirebaseUser,
  body: PushRequestBody
): Promise<{ status: number; payload: Record<string, unknown> }> {
  if (caller.isAnonymous) {
    return { status: 403, payload: { error: "Guests cannot send push notifications." } };
  }
  if (!hasFcmProvider(env)) {
    return { status: 503, payload: { configured: false, sent: 0, error: "Push service not configured yet." } };
  }

  const kind = body.kind;
  const targetUid = String(body.targetUid || "").trim();
  if (!targetUid || targetUid === caller.uid || !/^[A-Za-z0-9_-]{1,128}$/.test(targetUid)) {
    return { status: 400, payload: { error: "Invalid recipient." } };
  }
  if (kind !== "friend_request" && kind !== "jam_invite" && kind !== "friend_online") {
    return { status: 400, payload: { error: "Invalid push kind." } };
  }

  // Rate limit per caller (max 30 push triggers per 5 minutes)
  const rateKey = `push_rate:${caller.uid}`;
  const count = Number((await env.OTP_STORE.get(rateKey)) || "0");
  if (count >= 30) {
    return { status: 429, payload: { error: "Push rate limit reached. Try again soon." } };
  }
  await env.OTP_STORE.put(rateKey, String(count + 1), { expirationTtl: 300 });

  const sa = JSON.parse(env.FCM_SERVICE_ACCOUNT_JSON!) as ServiceAccount;
  const projectId = sa.project_id || env.FIREBASE_PROJECT_ID;
  const oauthToken = await getGoogleOAuthToken(sa);

  const safeSender = String(body.senderUsername || "listener")
    .replace(/[^a-zA-Z0-9_]/g, "")
    .slice(0, 24) || "listener";

  let title = "";
  let messageBody = "";
  let route = "notifications";
  let roomCode = "";
  let vibeText = "";

  if (kind === "friend_request") {
    if (!caller.emailVerified) {
      return { status: 403, payload: { error: "Only verified accounts can send friend requests." } };
    }
    const pairId = pairIdFor(caller.uid, targetUid);
    const fsDoc = await fsGet(projectId, oauthToken, `friendships/${encodeURIComponent(pairId)}`);
    if (
      !fsDoc ||
      readStr(fsDoc, "senderUid") !== caller.uid ||
      readStr(fsDoc, "receiverUid") !== targetUid ||
      readStr(fsDoc, "status") !== "pending"
    ) {
      return { status: 403, payload: { error: "Matching pending friend request not found." } };
    }
    title = "New friend request";
    messageBody = `@${safeSender} sent you a friend request — tap to accept or decline.`;
    route = "notifications";
  } else if (kind === "jam_invite") {
    if (!caller.emailVerified) {
      return { status: 403, payload: { error: "Only verified accounts can send Jam invites." } };
    }
    roomCode = String(body.roomCode || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
    if (roomCode.length < 6 || roomCode.length > 12) {
      return { status: 400, payload: { error: "Invalid Jam room code." } };
    }
    const jamDoc = await fsGet(projectId, oauthToken, `jamSessions/${encodeURIComponent(roomCode)}`);
    const hostUid = readStr(jamDoc || undefined, "hostUid");
    const members = readStrList(jamDoc || undefined, "memberUids");
    const invited = readStrList(jamDoc || undefined, "invitedUids");
    const isActive = Boolean(jamDoc?.active?.booleanValue);
    if (
      !jamDoc ||
      !isActive ||
      (caller.uid !== hostUid && !members.includes(caller.uid)) ||
      !invited.includes(targetUid)
    ) {
      return { status: 403, payload: { error: "Matching Jam invite not found." } };
    }
    const safeTrack = String(body.trackTitle || "").trim().slice(0, 80);
    title = `@${safeSender} invited you to Jam`;
    messageBody = safeTrack
      ? `Listening to "${safeTrack}" — tap to jump into room ${roomCode}!`
      : `Tap to jump into room ${roomCode} and listen together!`;
    route = "friends_jam";
  } else {
    // friend_online — mutual accepted friends only, 6h throttle per pair
    const pairId = pairIdFor(caller.uid, targetUid);
    const fsDoc = await fsGet(projectId, oauthToken, `friendships/${encodeURIComponent(pairId)}`);
    if (!fsDoc || readStr(fsDoc, "status") !== "accepted") {
      return { status: 403, payload: { error: "Not friends with recipient." } };
    }
    const onlineThrottleKey = `push_online:${caller.uid}:${targetUid}`;
    if (await env.OTP_STORE.get(onlineThrottleKey)) {
      return { status: 200, payload: { configured: true, sent: 0, throttled: true } };
    }
    await env.OTP_STORE.put(onlineThrottleKey, "1", { expirationTtl: 60 * 60 * 6 });
    vibeText = String(body.vibeText || "Online on EcoDot right now — start a Jam together!")
      .trim()
      .slice(0, 120);
    title = `@${safeSender} is online`;
    messageBody = vibeText;
    route = "friends_jam";
  }

  const tokens = await fsListTokens(projectId, oauthToken, targetUid);
  if (tokens.length === 0) {
    return { status: 200, payload: { configured: true, sent: 0 } };
  }

  const fcmUrl = `https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`;
  let sent = 0;

  for (const entry of tokens) {
    const resp = await fetch(fcmUrl, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${oauthToken}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        message: {
          token: entry.token,
          android: {
            priority: "HIGH",
            notification: {
              channel_id: "ecodot_friends_social",
              title,
              body: messageBody
            }
          },
          data: {
            kind,
            title,
            body: messageBody,
            route,
            senderUsername: safeSender,
            roomCode,
            vibeText
          }
        }
      })
    });
    if (resp.ok) {
      sent += 1;
    } else if (resp.status === 404 || resp.status === 400) {
      const errText = await resp.text().catch(() => "");
      if (errText.includes("UNREGISTERED") || errText.includes("NOT_FOUND")) {
        await fsDeleteDocByName(oauthToken, entry.docName);
      }
    }
  }

  return { status: 200, payload: { configured: true, sent } };
}
