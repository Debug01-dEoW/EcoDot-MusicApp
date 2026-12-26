# EcoDot Security Worker (Free Tier, No Bank Card)

Handles:
- Cryptographic **Firebase ID token verification** (RS256 via Google public JWKS — no private admin key stored)
- **New-device detection** via SHA-256 hash of a random app install UUID (never IMEI / serial / phone model)
- **Real 6-digit Email OTPs** (5-min auto-expiring KV TTL, 5-attempt lockout, max 3 emails per 15 min)
- **One-tap "Block This Device" email link** (HMAC-signed, revokes access immediately)
- **Cloudflare Turnstile** server-side bot protection
- Admin / Support Reply-To: `ecodothelpdesk@gmail.com`

## 5-Step Free Deploy (No Bank Card Required)

```powershell
cd cloudflare-worker
npm install
npx wrangler login
npx wrangler kv namespace create OTP_STORE
```

1. Copy the returned KV `id` into `wrangler.toml` (`REPLACE_WITH_YOUR_KV_NAMESPACE_ID`).
2. Add your secrets (values stay encrypted in Cloudflare, never committed to Git):
   ```powershell
   # Pick ONE email API (both have free tiers with no card):
   npx wrangler secret put RESEND_API_KEY
   # or:
   npx wrangler secret put BREVO_API_KEY

   # Generate any random 32+ char string for HMAC revoke links:
   npx wrangler secret put REVOKE_HMAC_SECRET

   # Optional — enables server-verified anti-bot checks:
   npx wrangler secret put TURNSTILE_SECRET_KEY
   ```
3. Update `SENDER_FROM` in `wrangler.toml` if using a verified sender domain (for Brevo, use your verified sender email).
4. Deploy:
   ```powershell
   npx wrangler deploy
   ```
5. Paste the printed `https://ecodot-security-worker.<your-subdomain>.workers.dev` URL into `SecurityWorkerClient.WORKER_BASE_URL` in the Android app and rebuild!
