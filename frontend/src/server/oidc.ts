import "server-only";
import * as client from "openid-client";
import { config } from "./config";

const globalForOidc = globalThis as unknown as { ragisOidc?: Promise<client.Configuration> };

/** Discovered OIDC configuration for the confidential `ragis-web` client (cached per process). */
export function oidc(): Promise<client.Configuration> {
  if (!globalForOidc.ragisOidc) {
    const c = config();
    const issuer = new URL(c.OIDC_ISSUER);
    // Plain HTTP is accepted only for a local development IdP.
    const localDev = issuer.protocol === "http:" && ["localhost", "127.0.0.1"].includes(issuer.hostname);
    globalForOidc.ragisOidc = client
      .discovery(issuer, c.OIDC_CLIENT_ID, undefined, client.ClientSecretPost(c.OIDC_CLIENT_SECRET),
        localDev ? { execute: [client.allowInsecureRequests] } : undefined)
      .catch((err) => {
        globalForOidc.ragisOidc = undefined; // retry discovery on the next request
        throw err;
      });
  }
  return globalForOidc.ragisOidc;
}

export const callbackUrl = () => new URL("/api/auth/callback/keycloak", config().APP_BASE_URL).toString();

/** Only same-origin relative paths are accepted as post-login destinations (no open redirects). */
export function safeReturnTo(value: string | null | undefined): string {
  if (!value || !value.startsWith("/") || value.startsWith("//") || value.startsWith("/\\")) {
    return "/";
  }
  return value;
}
