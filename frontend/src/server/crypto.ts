import "server-only";
import { createCipheriv, createDecipheriv, createHash, randomBytes } from "node:crypto";

/** AES-256-GCM authenticated encryption; output = base64(iv | tag | ciphertext). */
export function encrypt(plaintext: string, key: Buffer): string {
  const iv = randomBytes(12);
  const cipher = createCipheriv("aes-256-gcm", key, iv);
  const ciphertext = Buffer.concat([cipher.update(plaintext, "utf8"), cipher.final()]);
  return Buffer.concat([iv, cipher.getAuthTag(), ciphertext]).toString("base64");
}

/** Returns null when the payload was tampered with or encrypted under another key. */
export function decrypt(payload: string, key: Buffer): string | null {
  try {
    const raw = Buffer.from(payload, "base64");
    const decipher = createDecipheriv("aes-256-gcm", key, raw.subarray(0, 12));
    decipher.setAuthTag(raw.subarray(12, 28));
    return Buffer.concat([decipher.update(raw.subarray(28)), decipher.final()]).toString("utf8");
  } catch {
    return null;
  }
}

/** 256-bit random identifier, URL-safe. */
export function randomId(): string {
  return randomBytes(32).toString("base64url");
}

/** Storage key for a secret identifier, so a store dump never reveals live cookie values. */
export function hashId(id: string): string {
  return createHash("sha256").update(id).digest("hex");
}
