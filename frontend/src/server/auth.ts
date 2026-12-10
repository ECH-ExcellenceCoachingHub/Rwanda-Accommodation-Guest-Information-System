import "server-only";
import { redirect } from "next/navigation";
import { cache } from "react";
import * as client from "openid-client";
import { oidc } from "./oidc";
import {
  currentSessionId,
  deleteSession,
  readSession,
  type SessionUser,
  type StoredSession,
  withSessionLock,
  writeSession,
} from "./session";

/**
 * Data Access Layer for authentication. Every page, server action and API call obtains the user
 * and token through here. Portal checks here are for navigation only; the RAGIS API enforces all
 * authorization independently.
 */

export type Portal = "hotel" | "rnp" | "rra" | "admin";

export const PORTAL_INSTITUTION: Record<Portal, SessionUser["institution"]> = {
  hotel: "HOTEL",
  rnp: "RNP",
  rra: "RRA",
  admin: "PLATFORM",
};

export function portalFor(user: SessionUser): Portal | null {
  const entry = Object.entries(PORTAL_INSTITUTION).find(([, inst]) => inst === user.institution);
  return entry && user.roles.length > 0 ? (entry[0] as Portal) : null;
}

const REFRESH_MARGIN_SECONDS = 30;

/** Resolves the session once per request, refreshing the access token when it is about to expire. */
const activeSession = cache(async (): Promise<StoredSession | null> => {
  const id = await currentSessionId();
  if (!id) return null;
  let session = await readSession(id);
  if (!session) return null;
  if (session.accessTokenExpiresAt - Date.now() / 1000 > REFRESH_MARGIN_SECONDS) {
    await writeSession(id, session); // slide idle timeout
    return session;
  }
  if (!session.refreshToken) return null;

  const current = session;
  const refreshed = await withSessionLock(id, async () => {
    try {
      const tokens = await client.refreshTokenGrant(await oidc(), current.refreshToken!);
      const next: StoredSession = {
        ...current,
        accessToken: tokens.access_token,
        refreshToken: tokens.refresh_token ?? current.refreshToken,
        idToken: tokens.id_token ?? current.idToken,
        accessTokenExpiresAt: Math.floor(Date.now() / 1000) + (tokens.expiresIn() ?? 60),
      };
      await writeSession(id, next);
      return next;
    } catch {
      await deleteSession(id); // refresh token revoked or expired: sign out
      return null;
    }
  });
  if (refreshed) return refreshed;

  // Another request is refreshing: wait briefly for its result.
  for (let i = 0; i < 25; i++) {
    await new Promise((r) => setTimeout(r, 200));
    session = await readSession(id);
    if (!session) return null;
    if (session.accessTokenExpiresAt - Date.now() / 1000 > REFRESH_MARGIN_SECONDS) return session;
  }
  return null;
});

export async function getCurrentUser(): Promise<SessionUser | null> {
  return (await activeSession())?.user ?? null;
}

export async function getAccessToken(): Promise<string | null> {
  return (await activeSession())?.accessToken ?? null;
}

/** Requires a signed-in user (optionally of a portal); redirects to login or access-denied otherwise. */
export async function requireUser(portal?: Portal, returnTo?: string): Promise<SessionUser> {
  const user = await getCurrentUser();
  if (!user) {
    redirect(`/api/auth/login${returnTo ? `?returnTo=${encodeURIComponent(returnTo)}` : ""}`);
  }
  if (portal && (user.institution !== PORTAL_INSTITUTION[portal] || user.roles.length === 0)) {
    redirect("/access-denied");
  }
  return user;
}

export function hasRole(user: SessionUser, ...roles: string[]): boolean {
  return roles.some((r) => user.roles.includes(r));
}
