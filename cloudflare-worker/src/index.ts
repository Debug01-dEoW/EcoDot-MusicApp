// EcoDot Security Worker (Cloudflare Workers Free Tier + KV + Turnstile + Resend/Brevo)
// Handles:
//   - Cryptographic Firebase ID token verification (RS256 via Google JWKS)
//   - New-device login detection via SHA-256 hash of random install token (NO IMEI / NO phone model)
//   - Real 6-digit CSPRNG Email OTPs (5-min auto-expiry TTL, 5-attempt lockout, 3/15min rate limit)
//   - Server-verified Cloudflare Turnstile bot checks
//   - HMAC-signed one-tap "Not Me — Revoke Device" links from alert emails

import { verifyFirebaseIdToken } from "./auth";
import { buildDeviceApprovedEmail, buildNewDeviceOtpEmail, hasEmailProvider, sendSecurityEmail } from "./email";
import { JamRoomDO } from "./jamRoom";
import { handlePushNotify, hasFcmProvider, type PushRequestBody } from "./push";
import { verifyTurnstileToken } from "./turnstile";

export { JamRoomDO };

export interface Env {
  OTP_STORE: KVNamespace;
  JAM_ROOMS: DurableObjectNamespace;
  FIREBASE_PROJECT_ID: string;
  ADMIN_EMAIL: string;
  SENDER_NAME: string;
  SENDER_FROM: string;
  RESEND_API_KEY?: string;
  BREVO_API_KEY?: string;
  TURNSTILE_SECRET_KEY?: string;
  REVOKE_HMAC_SECRET?: string;
  FCM_SERVICE_ACCOUNT_JSON?: string;
}

const OTP_TTL_SEC = 300; // 5 minutes
const RATE_WINDOW_SEC = 900; // 15 minutes
const MAX_OTPS_PER_WINDOW = 3;
const MAX_VERIFY_ATTEMPTS = 5;
const TRUST_TTL_SEC = 60 * 60 * 24 * 180; // 180 days

interface OtpRecord {
  codeHash: string;
  attempts: number;
  createdAtMs: number;
  regionHint: string;
}

function jsonResponse(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff"
    }
  });
}

function htmlResponse(title: string, body: string, status = 200): Response {
  const html = `<!doctype html><html><body style="background:#09090b;color:#f5f5f7;font-family:Inter,Arial,sans-serif;padding:40px 20px;text-align:center;">
    <div style="max-width:440px;margin:0 auto;background:#121217;border:1px solid #26262e;border-radius:18px;padding:30px;">
      <h2 style="margin:0 0 12px;">${title}</h2>
      <p style="color:#b0b0b8;line-height:1.55;">${body}</p>
      <p style="color:#71717a;font-size:12px;margin-top:20px;">Support: ecodothelpdesk@gmail.com</p>
    </div></body></html>`;
  return new Response(html, {
    status,
    headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" }
  });
}

async function sha256Hex(input: string): Promise<string> {
  const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(input));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function constantTimeEquals(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  }
  return diff === 0;
}

function generateSixDigitOtp(): string {
  const arr = new Uint32Array(1);
  crypto.getRandomValues(arr);
  return String(100000 + (arr[0] % 900000));
}

function toBase64Url(bytes: Uint8Array): string {
  let s = "";
  bytes.forEach((b) => {
    s += String.fromCharCode(b);
  });
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

async function signRevokeToken(uid: string, deviceHash: string, secret: string): Promise<string> {
  const exp = Math.floor(Date.now() / 1000) + 60 * 60 * 24 * 7; // 7 days
  const payload = `${uid}.${deviceHash}.${exp}`;
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sig = new Uint8Array(await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(payload)));
  return `${payload}.${toBase64Url(sig)}`;
}

async function verifyRevokeToken(token: string, secret: string): Promise<{ uid: string; deviceHash: string } | null> {
  const parts = token.split(".");
  if (parts.length !== 4) return null;
  const [uid, deviceHash, expStr, providedSig] = parts;
  const exp = Number(expStr);
  if (!uid || !deviceHash || !Number.isFinite(exp) || exp < Math.floor(Date.now() / 1000)) {
    return null;
  }
  const payload = `${uid}.${deviceHash}.${expStr}`;
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const expectedSig = toBase64Url(new Uint8Array(await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(payload))));
  return constantTimeEquals(providedSig, expectedSig) ? { uid, deviceHash } : null;
}

function getRegionHint(request: Request): string {
  const cf = (request as unknown as { cf?: { country?: string; city?: string } }).cf;
  const country = cf?.country?.trim();
  const city = cf?.city?.trim();
  if (city && country) return `${city}, ${country}`;
  if (country) return country;
  return "Unknown region";
}

function isValidDeviceToken(token: unknown): token is string {
  return typeof token === "string" && token.trim().length >= 24 && token.trim().length <= 128;
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    const method = request.method.toUpperCase();

    if (method === "GET" && url.pathname === "/health") {
      return jsonResponse({
        ok: true,
        service: "ecodot-security",
        emailProviderReady: hasEmailProvider(env),
        turnstileEnabled: Boolean(env.TURNSTILE_SECRET_KEY?.trim()),
        realtimeJamReady: Boolean(env.JAM_ROOMS),
        fcmProviderReady: hasFcmProvider(env)
      });
    }

    // Real-time Jam room WebSocket upgrade (auth happens via first JSON frame inside JamRoomDO)
    const jamWsMatch = url.pathname.match(/^\/v1\/jam\/ws\/([A-Za-z0-9]{6,12})$/);
    if (jamWsMatch) {
      if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
        return jsonResponse({ error: "WebSocket upgrade required." }, 426);
      }
      const code = jamWsMatch[1].toUpperCase();
      const id = env.JAM_ROOMS.idFromName(code);
      const stub = env.JAM_ROOMS.get(id);
      const forwardUrl = new URL(request.url);
      forwardUrl.searchParams.set("code", code);
      return stub.fetch(new Request(forwardUrl.toString(), request));
    }

    // One-tap email link: "Not Me — Block/Revoke This Device"
    if (method === "GET" && url.pathname === "/v1/device/revoke") {
      const secret = env.REVOKE_HMAC_SECRET?.trim();
      const rawToken = url.searchParams.get("token") || "";
      if (!secret || !rawToken) {
        return htmlResponse("Invalid link", "This security link is incomplete or expired.", 400);
      }
      const verified = await verifyRevokeToken(rawToken, secret);
      if (!verified) {
        return htmlResponse("Link expired", "This security link is invalid or has already expired.", 400);
      }
      await env.OTP_STORE.delete(`trusted:${verified.uid}:${verified.deviceHash}`);
      await env.OTP_STORE.delete(`otp:${verified.uid}:${verified.deviceHash}`);
      await env.OTP_STORE.put(`revoked:${verified.uid}:${verified.deviceHash}`, "1", {
        expirationTtl: TRUST_TTL_SEC
      });
      return htmlResponse(
        "Device blocked",
        "That session has been revoked. If you didn't recognize it, please also reset your EcoDot password immediately."
      );
    }

    // POST endpoints require real Firebase Auth ID Token
    if (method !== "POST") {
      return jsonResponse({ error: "Method not allowed." }, 405);
    }

    try {
      const user = await verifyFirebaseIdToken(request.headers.get("Authorization"), env.FIREBASE_PROJECT_ID);
      if (user.isAnonymous) {
        return jsonResponse({ error: "Guest sessions do not support this feature." }, 403);
      }

      // Real FCM HTTP v1 push notifications (friend request, Jam invite, friend online)
      if (url.pathname === "/v1/push/notify") {
        const pushBody = (await request.json().catch(() => ({}))) as PushRequestBody;
        const result = await handlePushNotify(env, user, pushBody);
        return jsonResponse(result.payload, result.status);
      }

      const body = (await request.json().catch(() => ({}))) as {
        deviceToken?: string;
        code?: string;
        turnstileToken?: string;
      };

      if (!isValidDeviceToken(body.deviceToken)) {
        return jsonResponse({ error: "Invalid session token." }, 400);
      }

      const deviceHash = await sha256Hex(`${user.uid}:${body.deviceToken.trim()}`);
      const trustKey = `trusted:${user.uid}:${deviceHash}`;
      const revokedKey = `revoked:${user.uid}:${deviceHash}`;
      const otpKey = `otp:${user.uid}:${deviceHash}`;

      // 1. Check whether this device is already trusted or needs a 6-digit email OTP + alert
      if (url.pathname === "/v1/device/check-and-alert") {
        const isRevoked = await env.OTP_STORE.get(revokedKey);
        if (isRevoked) {
          return jsonResponse({ trusted: false, revoked: true, error: "This device was blocked by the account owner." }, 403);
        }

        const isTrusted = await env.OTP_STORE.get(trustKey);
        if (isTrusted) {
          return jsonResponse({ trusted: true, otpRequired: false });
        }

        if (!user.email) {
          return jsonResponse({ error: "No email address associated with this account." }, 400);
        }

        // Enforce server-side Cloudflare Turnstile bot protection when configured
        const ip = request.headers.get("CF-Connecting-IP");
        const turnstile = await verifyTurnstileToken(body.turnstileToken, env.TURNSTILE_SECRET_KEY, ip);
        if (!turnstile.ok) {
          return jsonResponse({ error: "Bot verification failed. Please retry." }, 403);
        }

        if (!hasEmailProvider(env)) {
          return jsonResponse({ error: "Security email service is not configured yet." }, 503);
        }

        // Strict rate limit: max 3 OTP emails per 15 minutes per user
        const rateKey = `rate:${user.uid}`;
        const currentCount = Number((await env.OTP_STORE.get(rateKey)) || "0");
        if (currentCount >= MAX_OTPS_PER_WINDOW) {
          return jsonResponse({ error: "Too many verification emails requested. Wait 15 minutes and try again." }, 429);
        }
        await env.OTP_STORE.put(rateKey, String(currentCount + 1), { expirationTtl: RATE_WINDOW_SEC });

        const code = generateSixDigitOtp();
        const codeHash = await sha256Hex(`${user.uid}:${deviceHash}:${code}`);
        const regionHint = getRegionHint(request);
        const timestampUtc = new Date().toISOString().replace("T", " ").slice(0, 19) + " UTC";

        const record: OtpRecord = {
          codeHash,
          attempts: 0,
          createdAtMs: Date.now(),
          regionHint
        };
        await env.OTP_STORE.put(otpKey, JSON.stringify(record), { expirationTtl: OTP_TTL_SEC });

        const revokeSecret = env.REVOKE_HMAC_SECRET?.trim() || (await sha256Hex(env.FIREBASE_PROJECT_ID));
        const revokeToken = await signRevokeToken(user.uid, deviceHash, revokeSecret);
        const revokeUrl = `${url.origin}/v1/device/revoke?token=${encodeURIComponent(revokeToken)}`;

        const emailPayload = buildNewDeviceOtpEmail({
          code,
          regionHint,
          timestampUtc,
          revokeUrl,
          adminEmail: env.ADMIN_EMAIL
        });

        await sendSecurityEmail(env, {
          to: user.email,
          subject: emailPayload.subject,
          html: emailPayload.html,
          text: emailPayload.text
        });

        return jsonResponse({
          trusted: false,
          otpRequired: true,
          expiresInSec: OTP_TTL_SEC
        });
      }

      // 2. Verify 6-digit OTP and mark device as trusted + send login confirmation notice
      if (url.pathname === "/v1/device/verify-otp") {
        const code = String(body.code || "").trim();
        if (!/^\d{6}$/.test(code)) {
          return jsonResponse({ error: "Enter all 6 digits." }, 400);
        }

        const rawRecord = await env.OTP_STORE.get(otpKey);
        if (!rawRecord) {
          return jsonResponse({ error: "Code expired or not found. Request a new code." }, 404);
        }

        const record = JSON.parse(rawRecord) as OtpRecord;
        if (record.attempts >= MAX_VERIFY_ATTEMPTS) {
          await env.OTP_STORE.delete(otpKey);
          return jsonResponse({ error: "Too many wrong attempts. Request a new code." }, 429);
        }

        const candidateHash = await sha256Hex(`${user.uid}:${deviceHash}:${code}`);
        if (!constantTimeEquals(candidateHash, record.codeHash)) {
          record.attempts += 1;
          await env.OTP_STORE.put(otpKey, JSON.stringify(record), { expirationTtl: OTP_TTL_SEC });
          return jsonResponse({ error: "Incorrect 6-digit code." }, 403);
        }

        await env.OTP_STORE.delete(otpKey);
        await env.OTP_STORE.put(
          trustKey,
          JSON.stringify({ verifiedAtMs: Date.now() }),
          { expirationTtl: TRUST_TTL_SEC }
        );

        if (user.email && hasEmailProvider(env)) {
          const revokeSecret = env.REVOKE_HMAC_SECRET?.trim() || (await sha256Hex(env.FIREBASE_PROJECT_ID));
          const revokeToken = await signRevokeToken(user.uid, deviceHash, revokeSecret);
          const revokeUrl = `${url.origin}/v1/device/revoke?token=${encodeURIComponent(revokeToken)}`;
          const approved = buildDeviceApprovedEmail({
            regionHint: getRegionHint(request),
            timestampUtc: new Date().toISOString().replace("T", " ").slice(0, 19) + " UTC",
            revokeUrl,
            adminEmail: env.ADMIN_EMAIL
          });
          await sendSecurityEmail(env, {
            to: user.email,
            subject: approved.subject,
            html: approved.html,
            text: approved.text
          }).catch(() => {});
        }

        return jsonResponse({ trusted: true, verified: true });
      }

      // 3. Revoke current session entry
      if (url.pathname === "/v1/device/logout") {
        await env.OTP_STORE.delete(otpKey);
        return jsonResponse({ ok: true });
      }

      return jsonResponse({ error: "Not found." }, 404);
    } catch {
      return jsonResponse({ error: "Request could not be verified." }, 401);
    }
  }
};
