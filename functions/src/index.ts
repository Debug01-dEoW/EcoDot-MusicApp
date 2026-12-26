import * as crypto from "crypto";
import * as admin from "firebase-admin";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";

admin.initializeApp();
const db = admin.firestore();

// Set via: npx -y firebase-tools@latest functions:secrets:set RESEND_API_KEY
const resendApiKey = defineSecret("RESEND_API_KEY");
const FROM_EMAIL = process.env.ECODOT_OTP_FROM_EMAIL || "EcoDot Security <onboarding@resend.dev>";
const ADMIN_EMAIL = "ecodothelpdesk@gmail.com";
const OTP_TTL_MS = 5 * 60 * 1000;
const RESEND_COOLDOWN_MS = 30 * 1000;
const MAX_OTP_ATTEMPTS = 5;

function sha256(value: string): string {
  return crypto.createHash("sha256").update(value).digest("hex");
}

function generateSixDigitOtp(): string {
  return crypto.randomInt(100000, 1000000).toString();
}

/**
 * Sends a real 6-digit Email OTP when signing in on a new device.
 * Enforce App Check (Play Integrity) in production by setting `enforceAppCheck: true`
 * once App Check is registered in Firebase Console.
 */
export const sendNewDeviceOtp = onCall(
  { secrets: [resendApiKey], enforceAppCheck: false },
  async (request) => {
    const auth = request.auth;
    if (!auth || auth.token.firebase?.sign_in_provider === "anonymous") {
      throw new HttpsError("unauthenticated", "Sign in with Google before requesting a 2FA code.");
    }

    const email = (auth.token.email || "").trim().toLowerCase();
    if (!email) {
      throw new HttpsError("failed-precondition", "No verified email attached to this account.");
    }

    const deviceToken = String(request.data?.deviceToken || "").trim();
    const deviceLabel = String(request.data?.deviceLabel || "Android Device").trim().slice(0, 80);
    if (deviceToken.length < 16) {
      throw new HttpsError("invalid-argument", "Invalid device token.");
    }

    const deviceHash = sha256(deviceToken);
    const challengeRef = db.collection("users").doc(auth.uid).collection("otpChallenges").doc(deviceHash);
    const existing = await challengeRef.get();
    const now = Date.now();

    if (existing.exists) {
      const lastSentMs = existing.data()?.sentAtMs || 0;
      if (now - lastSentMs < RESEND_COOLDOWN_MS) {
        const waitSec = Math.ceil((RESEND_COOLDOWN_MS - (now - lastSentMs)) / 1000);
        throw new HttpsError("resource-exhausted", `Wait ${waitSec}s before requesting another code.`);
      }
    }

    const code = generateSixDigitOtp();
    const codeHash = sha256(`${auth.uid}:${deviceHash}:${code}`);
    const expiresAtMs = now + OTP_TTL_MS;

    await challengeRef.set({
      codeHash,
      deviceLabel,
      sentAtMs: now,
      expiresAtMs,
      attempts: 0,
      verified: false
    });

    const apiKey = resendApiKey.value();
    const res = await fetch("https://api.resend.com/emails", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${apiKey}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        from: FROM_EMAIL,
        reply_to: ADMIN_EMAIL,
        to: [email],
        subject: `${code} is your EcoDot verification code`,
        html: `
          <div style="font-family:Inter,Arial,sans-serif;padding:24px;background:#0b0b0e;color:#f5f5f7;border-radius:16px">
            <h2 style="margin:0 0 8px">New device sign-in check</h2>
            <p style="color:#b0b0b8;margin:0 0 18px">Enter this 6-digit code in EcoDot to trust <strong>${deviceLabel}</strong>. It expires in 5 minutes.</p>
            <div style="font-size:32px;font-weight:700;letter-spacing:8px;padding:16px 20px;background:#16161c;border-radius:12px;display:inline-block">${code}</div>
            <p style="color:#777780;font-size:12px;margin:20px 0 0">If you didn't request this, ignore this email and revoke unfamiliar devices in Profile → Account & Security.</p>
          </div>
        `
      })
    });

    if (!res.ok) {
      const errBody = await res.text();
      await db.collection("securityAuditLogs").add({
        userId: auth.uid,
        eventType: "otp_send_failed",
        metadata: { status: res.status, deviceLabel, detail: errBody.slice(0, 200) },
        createdAt: admin.firestore.FieldValue.serverTimestamp()
      });
      throw new HttpsError("internal", "Failed to send verification email.");
    }

    await db.collection("securityAuditLogs").add({
      userId: auth.uid,
      eventType: "otp_sent",
      metadata: { deviceLabel },
      createdAt: admin.firestore.FieldValue.serverTimestamp()
    });

    return { ok: true, expiresAtMs };
  }
);

/**
 * Verifies a 6-digit Email OTP server-side and registers the device as trusted.
 */
export const verifyNewDeviceOtp = onCall(
  { enforceAppCheck: false },
  async (request) => {
    const auth = request.auth;
    if (!auth || auth.token.firebase?.sign_in_provider === "anonymous") {
      throw new HttpsError("unauthenticated", "Authentication required.");
    }

    const code = String(request.data?.code || "").trim();
    const deviceToken = String(request.data?.deviceToken || "").trim();
    const deviceLabel = String(request.data?.deviceLabel || "Android Device").trim().slice(0, 80);

    if (!/^\d{6}$/.test(code) || deviceToken.length < 16) {
      throw new HttpsError("invalid-argument", "Enter a valid 6-digit code.");
    }

    const deviceHash = sha256(deviceToken);
    const challengeRef = db.collection("users").doc(auth.uid).collection("otpChallenges").doc(deviceHash);
    const snap = await challengeRef.get();
    if (!snap.exists) {
      throw new HttpsError("not-found", "No active verification code found. Request a new one.");
    }

    const data = snap.data()!;
    if (Date.now() > Number(data.expiresAtMs || 0)) {
      await challengeRef.delete();
      throw new HttpsError("deadline-exceeded", "Verification code expired. Request a new code.");
    }

    const attempts = Number(data.attempts || 0);
    if (attempts >= MAX_OTP_ATTEMPTS) {
      await challengeRef.delete();
      throw new HttpsError("resource-exhausted", "Too many wrong attempts. Request a new code.");
    }

    const candidateHash = sha256(`${auth.uid}:${deviceHash}:${code}`);
    const match = crypto.timingSafeEqual(
      Buffer.from(candidateHash, "hex"),
      Buffer.from(String(data.codeHash || ""), "hex")
    );

    if (!match) {
      await challengeRef.update({ attempts: attempts + 1 });
      await db.collection("securityAuditLogs").add({
        userId: auth.uid,
        eventType: "otp_failed",
        metadata: { deviceLabel, attempts: attempts + 1 },
        createdAt: admin.firestore.FieldValue.serverTimestamp()
      });
      throw new HttpsError("permission-denied", "Incorrect 6-digit code.");
    }

    await db.collection("users").doc(auth.uid).collection("trustedDevices").doc(deviceHash).set({
      deviceLabel,
      verifiedAt: admin.firestore.FieldValue.serverTimestamp(),
      lastActiveAt: admin.firestore.FieldValue.serverTimestamp(),
      revoked: false
    });
    await challengeRef.delete();

    await db.collection("securityAuditLogs").add({
      userId: auth.uid,
      eventType: "new_device_verified",
      metadata: { deviceLabel },
      createdAt: admin.firestore.FieldValue.serverTimestamp()
    });

    return { ok: true, trusted: true };
  }
);

/**
 * Admin-only aggregate metrics endpoint (zero private playlist/backup exposure).
 */
export const getAdminDashboardSummary = onCall(async (request) => {
  const auth = request.auth;
  if (!auth) {
    throw new HttpsError("unauthenticated", "Admin sign-in required.");
  }
  const userDoc = await db.collection("users").doc(auth.uid).get();
  const isAdmin = auth.token.admin === true || userDoc.data()?.role === "admin";
  if (!isAdmin) {
    throw new HttpsError("permission-denied", "Admin access only.");
  }

  const usersSnap = await db.collection("users").get();
  const now = Date.now();
  let googleUsers = 0;
  let guestUsers = 0;
  let dau24h = 0;
  const countries: Record<string, number> = {};

  usersSnap.forEach((doc) => {
    const d = doc.data();
    if (d.isGuest) guestUsers += 1;
    else googleUsers += 1;
    const seenMs = d.lastSeenAt?.toMillis?.() || 0;
    if (now - seenMs <= 24 * 60 * 60 * 1000) dau24h += 1;
    const cc = String(d.countryCode || "ZZ");
    countries[cc] = (countries[cc] || 0) + 1;
  });

  const activeFestivalsSnap = await db.collection("festivalEvents").where("active", "==", true).get();

  return {
    totalUsers: usersSnap.size,
    googleUsers,
    guestUsers,
    dau24h,
    activeFestivals: activeFestivalsSnap.size,
    countryBreakdown: countries
  };
});
