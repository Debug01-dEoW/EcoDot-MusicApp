// Dual-provider transactional email sender (Resend OR Brevo — both free tier, no bank card).
// Sends New-Device Security Alerts, 6-Digit OTP codes, and "Not Me — Revoke" links.

export interface EmailEnv {
  RESEND_API_KEY?: string;
  BREVO_API_KEY?: string;
  SENDER_NAME: string;
  SENDER_FROM: string;
  ADMIN_EMAIL: string;
}

export interface EmailMessage {
  to: string;
  subject: string;
  html: string;
  text: string;
}

export function hasEmailProvider(env: EmailEnv): boolean {
  return Boolean(env.RESEND_API_KEY?.trim() || env.BREVO_API_KEY?.trim());
}

export async function sendSecurityEmail(env: EmailEnv, msg: EmailMessage): Promise<void> {
  const resendKey = env.RESEND_API_KEY?.trim();
  if (resendKey) {
    const resp = await fetch("https://api.resend.com/emails", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${resendKey}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        from: env.SENDER_FROM,
        to: [msg.to],
        reply_to: env.ADMIN_EMAIL,
        subject: msg.subject,
        html: msg.html,
        text: msg.text
      })
    });
    if (!resp.ok) {
      throw new Error(`Email delivery failed (${resp.status}).`);
    }
    return;
  }

  const brevoKey = env.BREVO_API_KEY?.trim();
  if (brevoKey) {
    const fromEmailMatch = env.SENDER_FROM.match(/<([^>]+)>/);
    const senderEmail = fromEmailMatch ? fromEmailMatch[1] : env.ADMIN_EMAIL;
    const resp = await fetch("https://api.brevo.com/v3/smtp/email", {
      method: "POST",
      headers: {
        "api-key": brevoKey,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        sender: { name: env.SENDER_NAME, email: senderEmail },
        replyTo: { name: "EcoDot Help Desk", email: env.ADMIN_EMAIL },
        to: [{ email: msg.to }],
        subject: msg.subject,
        htmlContent: msg.html,
        textContent: msg.text
      })
    });
    if (!resp.ok) {
      throw new Error(`Email delivery failed (${resp.status}).`);
    }
    return;
  }

  throw new Error("Email provider secret is not configured.");
}

function escapeHtml(raw: string): string {
  return raw
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

export function buildNewDeviceOtpEmail(params: {
  code: string;
  regionHint: string;
  timestampUtc: string;
  revokeUrl: string;
  adminEmail: string;
}): { subject: string; html: string; text: string } {
  const safeRegion = escapeHtml(params.regionHint);
  const safeTime = escapeHtml(params.timestampUtc);
  const safeRevoke = escapeHtml(params.revokeUrl);
  const safeAdmin = escapeHtml(params.adminEmail);
  const safeCode = escapeHtml(params.code);

  const subject = `${params.code} — New device sign-in on EcoDot`;
  const text = [
    "New device sign-in detected on your EcoDot account.",
    "",
    `Your 6-digit verification code: ${params.code}`,
    "Expires in: 5 minutes",
    `Time (UTC): ${params.timestampUtc}`,
    `Region: ${params.regionHint}`,
    "",
    `If this wasn't you, block this sign-in immediately: ${params.revokeUrl}`,
    `Need help? Contact ${params.adminEmail}`
  ].join("\n");

  const html = `
<!doctype html>
<html>
  <body style="margin:0;padding:24px;background:#09090b;font-family:Inter,Arial,sans-serif;color:#f5f5f7;">
    <div style="max-width:480px;margin:0 auto;background:#121217;border:1px solid #26262e;border-radius:18px;padding:28px;">
      <div style="font-size:12px;letter-spacing:1.4px;text-transform:uppercase;color:#9ca3af;margin-bottom:10px;">EcoDot Security Alert</div>
      <h2 style="margin:0 0 10px;font-size:21px;color:#ffffff;">New device sign-in detected</h2>
      <p style="margin:0 0 18px;font-size:14px;line-height:1.55;color:#c7c7d1;">
        Enter this 6-digit code in EcoDot to approve the new sign-in. This code expires in <strong>5 minutes</strong>.
      </p>
      <div style="text-align:center;background:#1b1b22;border:1px solid #2f2f39;border-radius:14px;padding:18px;margin-bottom:20px;">
        <span style="font-size:34px;font-weight:700;letter-spacing:10px;color:#ffffff;">${safeCode}</span>
      </div>
      <p style="margin:0 0 6px;font-size:12.5px;color:#a1a1aa;"><strong>Time:</strong> ${safeTime}</p>
      <p style="margin:0 0 20px;font-size:12.5px;color:#a1a1aa;"><strong>Approximate region:</strong> ${safeRegion}</p>
      <div style="border-top:1px solid #24242c;padding-top:16px;">
        <p style="margin:0 0 12px;font-size:12.5px;color:#d4d4d8;">
          Wasn't you? Cancel this login right away:
        </p>
        <a href="${safeRevoke}" style="display:inline-block;background:#ef4444;color:#ffffff;text-decoration:none;font-size:13px;font-weight:600;padding:10px 18px;border-radius:999px;">
          Block This Device
        </a>
      </div>
      <p style="margin:22px 0 0;font-size:11.5px;color:#71717a;">
        EcoDot Help Desk: <a href="mailto:${safeAdmin}" style="color:#a1a1aa;">${safeAdmin}</a>
      </p>
    </div>
  </body>
</html>`;

  return { subject, html, text };
}

export function buildDeviceApprovedEmail(params: {
  regionHint: string;
  timestampUtc: string;
  revokeUrl: string;
  adminEmail: string;
}): { subject: string; html: string; text: string } {
  const safeRegion = escapeHtml(params.regionHint);
  const safeTime = escapeHtml(params.timestampUtc);
  const safeRevoke = escapeHtml(params.revokeUrl);
  const safeAdmin = escapeHtml(params.adminEmail);

  const subject = "Security notice: New device signed in to EcoDot";
  const text = [
    "A new device just completed verification and signed in to your EcoDot account.",
    `Time (UTC): ${params.timestampUtc}`,
    `Region: ${params.regionHint}`,
    "",
    `If you don't recognize this login, revoke it immediately: ${params.revokeUrl}`,
    `Need help? Contact ${params.adminEmail}`
  ].join("\n");

  const html = `
<!doctype html>
<html>
  <body style="margin:0;padding:24px;background:#09090b;font-family:Inter,Arial,sans-serif;color:#f5f5f7;">
    <div style="max-width:480px;margin:0 auto;background:#121217;border:1px solid #26262e;border-radius:18px;padding:28px;">
      <div style="font-size:12px;letter-spacing:1.4px;text-transform:uppercase;color:#9ca3af;margin-bottom:10px;">EcoDot Security Notice</div>
      <h2 style="margin:0 0 10px;font-size:20px;color:#ffffff;">New device approved</h2>
      <p style="margin:0 0 16px;font-size:14px;line-height:1.55;color:#c7c7d1;">
        A new session was verified and added to your EcoDot account.
      </p>
      <p style="margin:0 0 6px;font-size:12.5px;color:#a1a1aa;"><strong>Time:</strong> ${safeTime}</p>
      <p style="margin:0 0 20px;font-size:12.5px;color:#a1a1aa;"><strong>Approximate region:</strong> ${safeRegion}</p>
      <a href="${safeRevoke}" style="display:inline-block;background:#ef4444;color:#ffffff;text-decoration:none;font-size:13px;font-weight:600;padding:10px 18px;border-radius:999px;">
        Not Me — Revoke Device
      </a>
      <p style="margin:22px 0 0;font-size:11.5px;color:#71717a;">
        EcoDot Help Desk: <a href="mailto:${safeAdmin}" style="color:#a1a1aa;">${safeAdmin}</a>
      </p>
    </div>
  </body>
</html>`;

  return { subject, html, text };
}
