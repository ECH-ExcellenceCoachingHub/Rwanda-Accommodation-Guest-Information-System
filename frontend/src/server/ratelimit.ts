import "server-only";
import { createHash } from "node:crypto";
import { headers } from "next/headers";
import { redis } from "./redis";

/**
 * Per-client limits for the public QR pages, which the API cannot apply itself because it only
 * sees this server. Counters live in Redis under a hash of the client address (the address itself
 * is not stored). If Redis is unreachable the request is allowed, as in the API (assumption A-15).
 */
export async function clientKey(): Promise<string> {
  const h = await headers();
  // Behind the ingress the first X-Forwarded-For entry is the client; locally there is none.
  const forwarded = h.get("x-forwarded-for")?.split(",")[0]?.trim();
  const address = forwarded || h.get("x-real-ip") || "local";
  return createHash("sha256").update(address).digest("hex").slice(0, 32);
}

export type LimitResult = { allowed: true } | { allowed: false; retryAfterSeconds: number };

export async function limitClient(policy: string, limit: number, windowSeconds: number): Promise<LimitResult> {
  const key = `ragis:web-rl:${policy}:${await clientKey()}`;
  try {
    const client = await redis();
    const count = await client.incr(key);
    if (count === 1) await client.expire(key, windowSeconds);
    if (count > limit) {
      const ttl = await client.ttl(key);
      return { allowed: false, retryAfterSeconds: ttl > 0 ? ttl : windowSeconds };
    }
    return { allowed: true };
  } catch (e) {
    console.warn(`rate limiter unavailable (policy=${policy}): ${(e as Error).name}`);
    return { allowed: true };
  }
}
