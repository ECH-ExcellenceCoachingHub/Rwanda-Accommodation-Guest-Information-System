import { createHmac } from "node:crypto";
import { existsSync, readFileSync, writeFileSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import { expect, type Page } from "@playwright/test";

/**
 * Login helpers for the SYNTHETIC development users. Credentials come from the environment or,
 * for local runs, from deploy/compose/.env (gitignored). Never point these tests at a
 * non-development identity provider.
 */

function devEnv(): Record<string, string> {
  const file = path.resolve(__dirname, "../../../deploy/compose/.env");
  const values: Record<string, string> = {};
  if (existsSync(file)) {
    for (const line of readFileSync(file, "utf-8").split(/\r?\n/)) {
      const i = line.indexOf("=");
      if (line && !line.startsWith("#") && i > 0) values[line.slice(0, i).trim()] = line.slice(i + 1).trim();
    }
  }
  return values;
}

function credential(name: string): string {
  const value = process.env[name] ?? devEnv()[name];
  if (!value) throw new Error(`${name} is not set (environment or deploy/compose/.env)`);
  return value;
}

/** RFC 6238 TOTP (SHA-1, 6 digits, 30 s) over the ASCII seed configured in the dev realm. */
export function totp(secret: string, time = Date.now()): string {
  const counter = Buffer.alloc(8);
  counter.writeBigUInt64BE(BigInt(Math.floor(time / 1000 / 30)));
  const digest = createHmac("sha1", Buffer.from(secret, "utf-8")).update(counter).digest();
  const offset = digest[digest.length - 1] & 0x0f;
  const code = (digest.readUInt32BE(offset) & 0x7fffffff) % 1_000_000;
  return code.toString().padStart(6, "0");
}

// Keycloak refuses a code that the same user already used. Remember the last window per user in a
// temp file, so back-to-back runs (separate processes) do not reuse a code either.
const WINDOW_FILE = path.join(os.tmpdir(), "ragis-e2e-totp-windows.json");

function readWindows(): Record<string, number> {
  try {
    return JSON.parse(readFileSync(WINDOW_FILE, "utf-8")) as Record<string, number>;
  } catch {
    return {};
  }
}

async function freshCode(username: string): Promise<string> {
  let window = Math.floor(Date.now() / 30_000);
  if ((readWindows()[username] ?? -1) >= window) {
    await new Promise((r) => setTimeout(r, (window + 1) * 30_000 - Date.now() + 500));
    window = Math.floor(Date.now() / 30_000);
  }
  writeFileSync(WINDOW_FILE, JSON.stringify({ ...readWindows(), [username]: window }));
  return totp(credential("RAGIS_TEST_OTP_SECRET"));
}

export type SyntheticUser =
  | "hotel.manager" | "hotel.receptionist" | "rnp.officer" | "rnp.supervisor"
  | "rra.analyst" | "rra.supervisor" | "platform.admin" | "security.auditor";

/** Opens `target`, completes the Keycloak login and waits until the app has the page again. */
export async function signIn(page: Page, username: SyntheticUser, target: string) {
  await page.goto(target);
  await expect(page).toHaveURL(/\/realms\/ragis\//);
  await page.locator("#username").fill(username);
  await page.locator("#password").fill(credential("RAGIS_TEST_USER_PASSWORD"));
  await page.locator("#kc-login").click();
  await page.locator("#otp").fill(await freshCode(username));
  await page.locator("#kc-login").click();
  const appHost = new URL(process.env.E2E_BASE_URL ?? "http://localhost:3000").host;
  await page.waitForURL((url) => url.host === appHost && !url.pathname.startsWith("/api/auth"), { timeout: 30_000 });
}

export async function signOut(page: Page) {
  await page.getByRole("button", { name: "Sign out" }).click();
  await page.waitForURL((url) => url.pathname === "/" && !url.pathname.startsWith("/api/auth"));
  // The session is gone server-side: portal pages send us back to the identity provider.
  await page.goto("/hotel");
  await expect(page).toHaveURL(/\/realms\/ragis\//);
}
