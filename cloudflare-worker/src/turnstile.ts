// Server-side Cloudflare Turnstile bot verification.
// If TURNSTILE_SECRET_KEY is not configured yet, returns ok=true with enforced=false.

export interface TurnstileCheckResult {
  ok: boolean;
  enforced: boolean;
}

export async function verifyTurnstileToken(
  token: string | undefined,
  secretKey: string | undefined,
  remoteIp: string | null
): Promise<TurnstileCheckResult> {
  if (!secretKey || !secretKey.trim()) {
    return { ok: true, enforced: false };
  }
  if (!token || token.trim().length < 10) {
    return { ok: false, enforced: true };
  }

  const form = new FormData();
  form.append("secret", secretKey.trim());
  form.append("response", token.trim());
  if (remoteIp) form.append("remoteip", remoteIp);

  const resp = await fetch("https://challenges.cloudflare.com/turnstile/v0/siteverify", {
    method: "POST",
    body: form
  });
  if (!resp.ok) {
    return { ok: false, enforced: true };
  }
  const json = (await resp.json()) as { success?: boolean };
  return { ok: Boolean(json.success), enforced: true };
}
