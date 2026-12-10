import { NextResponse, type NextRequest } from "next/server";
import * as client from "openid-client";
import { callbackUrl, oidc, safeReturnTo } from "@/server/oidc";
import { LOGIN_COOKIE, cookieOptions, saveLoginTransaction } from "@/server/session";

/** Starts the OIDC authorization code flow with PKCE (S256), state and nonce. */
export async function GET(request: NextRequest) {
  const config = await oidc();
  const codeVerifier = client.randomPKCECodeVerifier();
  const state = client.randomState();
  const nonce = client.randomNonce();
  await saveLoginTransaction(state, {
    codeVerifier,
    nonce,
    returnTo: safeReturnTo(request.nextUrl.searchParams.get("returnTo")),
  });
  const url = client.buildAuthorizationUrl(config, {
    redirect_uri: callbackUrl(),
    scope: "openid",
    code_challenge: await client.calculatePKCECodeChallenge(codeVerifier),
    code_challenge_method: "S256",
    state,
    nonce,
  });
  const response = NextResponse.redirect(url);
  // Binds the login to this browser: the callback must present the same state (login CSRF protection).
  response.cookies.set(LOGIN_COOKIE, state, cookieOptions(600));
  return response;
}
