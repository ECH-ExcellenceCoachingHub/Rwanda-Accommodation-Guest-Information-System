import { randomBytes } from "node:crypto";
import { describe, expect, it } from "vitest";
import { decrypt, encrypt, hashId, randomId } from "./crypto";

const key = randomBytes(32);

describe("session encryption", () => {
  it("round-trips and uses a fresh IV each time", () => {
    const a = encrypt('{"sub":"synthetic"}', key);
    const b = encrypt('{"sub":"synthetic"}', key);
    expect(a).not.toBe(b);
    expect(decrypt(a, key)).toBe('{"sub":"synthetic"}');
  });

  it("rejects tampered ciphertext", () => {
    const raw = Buffer.from(encrypt("payload", key), "base64");
    raw[raw.length - 1] ^= 0x01;
    expect(decrypt(raw.toString("base64"), key)).toBeNull();
  });

  it("rejects payloads encrypted under another key", () => {
    expect(decrypt(encrypt("payload", key), randomBytes(32))).toBeNull();
  });

  it("returns null for garbage instead of throwing", () => {
    expect(decrypt("not-base64-at-all", key)).toBeNull();
    expect(decrypt("", key)).toBeNull();
  });
});

describe("identifiers", () => {
  it("generates 256-bit URL-safe ids", () => {
    const id = randomId();
    expect(id).toMatch(/^[A-Za-z0-9_-]{43}$/);
    expect(randomId()).not.toBe(id);
  });

  it("hashes ids deterministically without revealing them", () => {
    expect(hashId("abc")).toBe(hashId("abc"));
    expect(hashId("abc")).toMatch(/^[0-9a-f]{64}$/);
    expect(hashId("abc")).not.toContain("abc");
  });
});
