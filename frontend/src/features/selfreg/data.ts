import "server-only";
import type { components } from "@/api/schema";
import { ApiError } from "@/server/api";
import { publicApi, unwrapPublic } from "@/server/public-api";
import { readReceipt, readSession, type StoredSession } from "./session";

export type Receipt = components["schemas"]["ReceiptView"];
export type Country = components["schemas"]["CountryView"];

/** Version of the privacy notice text in ./notice.tsx; must equal the API's consent version. */
export const NOTICE_VERSION = "2026-12-v1";

export const QR_TOKEN = /^[A-Za-z0-9_-]{10,40}\.[A-Za-z0-9_-]{10,40}$/;

/** The registration session this device opened for the token, if still valid. */
export async function currentSession(token: string): Promise<StoredSession | null> {
  return readSession(token);
}

export async function getPublicCountries(): Promise<Country[]> {
  return unwrapPublic(await publicApi().GET("/api/v1/public/reference/countries"));
}

/** Status of this device's submission, if it has one. */
export async function myRegistration(): Promise<Receipt | null> {
  const receipt = await readReceipt();
  if (!receipt) return null;
  try {
    return unwrapPublic(await publicApi().POST("/api/v1/public/registration/status", { body: receipt }));
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) return null;
    throw e;
  }
}
