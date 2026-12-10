import "server-only";
import { createHash } from "node:crypto";
import { cookies } from "next/headers";
import { isSecureDeployment } from "@/server/config";

/**
 * Cookies of the guest's own device during QR self-registration. They hold the random secrets the
 * API handed out (session and status), so only this device can submit once and later see the
 * status. httpOnly: page scripts cannot read them. Scoped to /register.
 */
const SESSION = "ragis_reg_session";
const RECEIPT = "ragis_reg_receipt";

export type StoredSession = {
  tokenHash: string;
  sessionId: string;
  secret: string;
  expiresAt: string;
  consentVersion: string;
  facility: { name?: string; facilityCode?: string; districtName?: string };
};

export type StoredReceipt = { reference: string; secret: string };

export const tokenHash = (token: string) => createHash("sha256").update(token).digest("hex").slice(0, 32);

function options(maxAgeSeconds: number) {
  return {
    httpOnly: true,
    secure: isSecureDeployment(),
    sameSite: "lax" as const,
    path: "/register",
    maxAge: Math.max(1, Math.floor(maxAgeSeconds)),
  };
}

function parse<T>(raw: string | undefined): T | null {
  if (!raw) return null;
  try {
    return JSON.parse(raw) as T;
  } catch {
    return null;
  }
}

/** The open session for this QR token, if this device has one that has not expired. */
export async function readSession(token: string): Promise<StoredSession | null> {
  const s = parse<StoredSession>((await cookies()).get(SESSION)?.value);
  if (!s || s.tokenHash !== tokenHash(token) || Date.parse(s.expiresAt) <= Date.now()) return null;
  return s;
}

export async function writeSession(s: StoredSession) {
  (await cookies()).set(SESSION, JSON.stringify(s), options((Date.parse(s.expiresAt) - Date.now()) / 1000));
}

export async function clearSession() {
  (await cookies()).set(SESSION, "", options(1));
}

export async function readReceipt(): Promise<StoredReceipt | null> {
  return parse<StoredReceipt>((await cookies()).get(RECEIPT)?.value);
}

export async function writeReceipt(r: StoredReceipt, expiresAt: string | undefined) {
  const seconds = expiresAt ? (Date.parse(expiresAt) - Date.now()) / 1000 + 7 * 86400 : 8 * 86400;
  (await cookies()).set(RECEIPT, JSON.stringify(r), options(seconds));
}
