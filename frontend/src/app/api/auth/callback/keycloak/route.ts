import { NextResponse, type NextRequest } from "next/server";
import * as client from "openid-client";
import { config } from "@/server/config";
import { callbackUrl, oidc } from "@/server/oidc";
import {
  LOGIN_COOKIE,
  SESSION_COOKIE,
  consumeLoginTransaction,
  cookieOptions,
  createSession,
  type SessionUser,
} from "@/server/session";
import { portalFor } from "@/server/auth";

function fail(reason: string) {
  const response = NextResponse.redirect(new URL(`/sign-in-failed?reason=${reason}`, config().APP_BASE_URL));
  response.cookies.delete(LOGIN_COOKIE);
  return response;
}

/** Completes the OIDC flow: verifies state/PKCE/nonce, creates the server-side session. */
export async function GET(request: NextRequest) {
  const state = request.nextUrl.searchParams.get("state");
  const boundState = request.cookies.get(LOGIN_COOKIE)?.value;
  if (!state || !boundState || state !== boundState) return fail("state");
  const tx = await consumeLoginTransaction(state);
  if (!tx) return fail("expired");

  let tokens;
  try {
    // Rebuild the callback URL on the configured public origin (the server may sit behind a proxy).
    const current = new URL(callbackUrl());
    current.search = request.nextUrl.search;
    tokens = await client.authorizationCodeGrant(await oidc(), current, {
      pkceCodeVerifier: tx.codeVerifier,
      expectedState: state,
      expectedNonce: tx.nonce,
    });
  } catch {
    return fail("token");
  }

  // The API's view of the caller (institution-consistent roles, jurisdiction) drives navigation.
  const me = await fetch(new URL("/api/v1/auth/me", config().RAGIS_API_BASE_URL), {
    headers: { Authorization: `Bearer ${tokens.access_token}` },
    cache: "no-store",
  });
  if (!me.ok) return fail("profile");
  const profile = (await me.json()) as SessionUser;

  const now = Math.floor(Date.now() / 1000);
  const sessionId = await createSession({
    user: {
      subject: profile.subject,
      username: profile.username,
      institution: profile.institution ?? null,
      roles: profile.roles ?? [],
      jurisdictionProvince: profile.jurisdictionProvince ?? null,
      jurisdictionDistrict: profile.jurisdictionDistrict ?? null,
    },
    accessToken: tokens.access_token,
    refreshToken: tokens.refresh_token ?? null,
    idToken: tokens.id_token ?? null,
    accessTokenExpiresAt: now + (tokens.expiresIn() ?? 60),
    createdAt: now,
  });

  const portal = portalFor({ ...profile, roles: profile.roles ?? [] } as SessionUser);
  const destination = tx.returnTo !== "/" ? tx.returnTo : portal ? `/${portal}` : "/access-denied";
  const response = NextResponse.redirect(new URL(destination, config().APP_BASE_URL));
  response.cookies.set(SESSION_COOKIE, sessionId, cookieOptions(config().SESSION_ABSOLUTE_SECONDS));
  response.cookies.delete(LOGIN_COOKIE);
  return response;
}
