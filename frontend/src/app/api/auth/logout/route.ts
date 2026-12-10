import { NextResponse, type NextRequest } from "next/server";
import * as client from "openid-client";
import { config } from "@/server/config";
import { oidc } from "@/server/oidc";
import { SESSION_COOKIE, deleteSession, readSession } from "@/server/session";

/**
 * Signs out locally and at the identity provider. POST only, and only from our own origin,
 * so a third-party page cannot log users out (CSRF).
 */
export async function POST(request: NextRequest) {
  const origin = request.headers.get("origin");
  if (origin !== new URL(config().APP_BASE_URL).origin) {
    return new NextResponse("Forbidden", { status: 403 });
  }
  const id = request.cookies.get(SESSION_COOKIE)?.value;
  const session = id ? await readSession(id) : null;
  if (id) await deleteSession(id);

  const params: Record<string, string> = { post_logout_redirect_uri: new URL("/", config().APP_BASE_URL).toString() };
  if (session?.idToken) params.id_token_hint = session.idToken;
  const response = NextResponse.redirect(client.buildEndSessionUrl(await oidc(), params), 303);
  response.cookies.delete(SESSION_COOKIE);
  return response;
}
