// Cryptographic RS256 verification for Firebase ID tokens using Google's public JWKS.
// Requires ZERO private Firebase Admin service-account key inside the Worker.

const JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

interface JwkKey extends JsonWebKey {
  kid?: string;
}

interface JwksCache {
  keys: JwkKey[];
  expiresAtMs: number;
}

let jwksCache: JwksCache | null = null;

export interface VerifiedFirebaseUser {
  uid: string;
  email: string;
  emailVerified: boolean;
  provider: string;
  isAnonymous: boolean;
}

function base64UrlToUint8Array(input: string): Uint8Array<ArrayBuffer> {
  const padded = input.replace(/-/g, "+").replace(/_/g, "/").padEnd(Math.ceil(input.length / 4) * 4, "=");
  const binary = atob(padded);
  const buffer = new ArrayBuffer(binary.length);
  const bytes = new Uint8Array(buffer);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function decodeJsonPart<T>(segment: string): T {
  const bytes = base64UrlToUint8Array(segment);
  return JSON.parse(new TextDecoder().decode(bytes)) as T;
}

async function fetchJwks(): Promise<JwkKey[]> {
  const now = Date.now();
  if (jwksCache && now < jwksCache.expiresAtMs) {
    return jwksCache.keys;
  }
  const resp = await fetch(JWKS_URL);
  if (!resp.ok) {
    throw new Error("Unable to fetch public signing keys.");
  }
  const data = (await resp.json()) as { keys?: JwkKey[] };
  if (!Array.isArray(data.keys) || data.keys.length === 0) {
    throw new Error("Invalid JWKS payload.");
  }
  jwksCache = {
    keys: data.keys,
    expiresAtMs: now + 60 * 60 * 1000
  };
  return data.keys;
}

export async function verifyFirebaseIdToken(
  authHeader: string | null,
  projectId: string
): Promise<VerifiedFirebaseUser> {
  if (!authHeader || !authHeader.startsWith("Bearer ")) {
    throw new Error("Missing authentication token.");
  }
  const token = authHeader.slice(7).trim();
  const parts = token.split(".");
  if (parts.length !== 3) {
    throw new Error("Malformed token.");
  }

  const header = decodeJsonPart<{ alg?: string; kid?: string }>(parts[0]);
  if (header.alg !== "RS256" || !header.kid) {
    throw new Error("Unsupported token algorithm.");
  }

  const payload = decodeJsonPart<{
    iss?: string;
    aud?: string;
    exp?: number;
    iat?: number;
    sub?: string;
    email?: string;
    email_verified?: boolean;
    firebase?: { sign_in_provider?: string };
  }>(parts[1]);

  const nowSec = Math.floor(Date.now() / 1000);
  const expectedIssuer = `https://securetoken.google.com/${projectId}`;
  if (payload.iss !== expectedIssuer || payload.aud !== projectId) {
    throw new Error("Invalid token audience or issuer.");
  }
  if (!payload.sub || typeof payload.exp !== "number" || payload.exp <= nowSec) {
    throw new Error("Authentication token expired.");
  }
  if (typeof payload.iat === "number" && payload.iat > nowSec + 300) {
    throw new Error("Token issued in the future.");
  }

  const keys = await fetchJwks();
  const matching = keys.find((k) => k.kid === header.kid);
  if (!matching) {
    jwksCache = null;
    throw new Error("Unknown signing key.");
  }

  const cryptoKey = await crypto.subtle.importKey(
    "jwk",
    matching,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );
  const signedData = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
  const signature = base64UrlToUint8Array(parts[2]);
  const valid = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", cryptoKey, signature, signedData);
  if (!valid) {
    throw new Error("Invalid token signature.");
  }

  const provider = payload.firebase?.sign_in_provider || "unknown";
  return {
    uid: payload.sub,
    email: (payload.email || "").trim().toLowerCase(),
    emailVerified: Boolean(payload.email_verified),
    provider,
    isAnonymous: provider === "anonymous"
  };
}
