import "server-only";
import { cookies } from "next/headers";
import { config, isSecureDeployment } from "./config";
import { decrypt, encrypt, hashId, randomId } from "./crypto";
import { redis } from "./redis";

/**
 * Server-side sessions (BFF pattern). The browser holds only an opaque, HttpOnly cookie; tokens
 * and user attributes live encrypted (AES-256-GCM) in Redis under the SHA-256 of the cookie value.
 */

export const SESSION_COOKIE = "ragis_session";
export const LOGIN_COOKIE = "ragis_login";

export type Institution = "HOTEL" | "RNP" | "RRA" | "PLATFORM";

export type SessionUser = {
  subject: string;
  username: string;
  institution: Institution | null;
  roles: string[];
  jurisdictionProvince: string | null;
  jurisdictionDistrict: string | null;
};

export type StoredSession = {
  user: SessionUser;
  accessToken: string;
  refreshToken: string | null;
  idToken: string | null;
  /** epoch seconds */
  accessTokenExpiresAt: number;
  /** epoch seconds; enforces the absolute session lifetime */
  createdAt: number;
};

export type LoginTransaction = { codeVerifier: string; nonce: string; returnTo: string };

const key = () => Buffer.from(config().SESSION_ENCRYPTION_KEY, "base64");
const sessionKey = (id: string) => `ragis:session:${hashId(id)}`;
const lockKey = (id: string) => `ragis:session-lock:${hashId(id)}`;
const loginKey = (state: string) => `ragis:login:${hashId(state)}`;

export function cookieOptions(maxAgeSeconds: number) {
  return {
    httpOnly: true,
    secure: isSecureDeployment(),
    sameSite: "lax" as const,
    path: "/",
    maxAge: maxAgeSeconds,
  };
}

export async function currentSessionId(): Promise<string | null> {
  const value = (await cookies()).get(SESSION_COOKIE)?.value;
  return value && /^[A-Za-z0-9_-]{43}$/.test(value) ? value : null;
}

export async function readSession(id: string): Promise<StoredSession | null> {
  const client = await redis();
  const payload = await client.get(sessionKey(id));
  if (!payload) return null;
  const json = decrypt(payload, key());
  if (!json) return null;
  const session = JSON.parse(json) as StoredSession;
  if (Date.now() / 1000 - session.createdAt > config().SESSION_ABSOLUTE_SECONDS) {
    await client.del(sessionKey(id));
    return null;
  }
  return session;
}

/** Writes the session and slides the idle timeout. */
export async function writeSession(id: string, session: StoredSession): Promise<void> {
  const client = await redis();
  await client.set(sessionKey(id), encrypt(JSON.stringify(session), key()), {
    expiration: { type: "EX", value: config().SESSION_IDLE_SECONDS },
  });
}

export async function createSession(session: StoredSession): Promise<string> {
  const id = randomId();
  await writeSession(id, session);
  return id;
}

export async function deleteSession(id: string): Promise<void> {
  const client = await redis();
  await client.del(sessionKey(id));
}

/** Short exclusive lock so concurrent requests do not race to rotate the same refresh token. */
export async function withSessionLock<T>(id: string, fn: () => Promise<T>): Promise<T | null> {
  const client = await redis();
  const acquired = await client.set(lockKey(id), "1", { condition: "NX", expiration: { type: "PX", value: 10_000 } });
  if (acquired !== "OK") return null;
  try {
    return await fn();
  } finally {
    await client.del(lockKey(id));
  }
}

export async function saveLoginTransaction(state: string, tx: LoginTransaction): Promise<void> {
  const client = await redis();
  await client.set(loginKey(state), encrypt(JSON.stringify(tx), key()), { expiration: { type: "EX", value: 600 } });
}

/** One-time read: the transaction is deleted as it is consumed. */
export async function consumeLoginTransaction(state: string): Promise<LoginTransaction | null> {
  const client = await redis();
  const payload = await client.getDel(loginKey(state));
  const json = payload ? decrypt(payload, key()) : null;
  return json ? (JSON.parse(json) as LoginTransaction) : null;
}
