import { NextResponse, type NextRequest } from "next/server";

const PORTAL = /^\/(hotel|rnp|rra|admin)(\/|$)/;

/**
 * Content-Security-Policy, built per deployment at runtime (not in next.config, whose headers are
 * fixed at build time): sign-out is a form POST that the server answers with a redirect to the
 * identity provider's end-session endpoint, and browsers apply `form-action` to that redirect, so
 * the issuer's origin must be allowed there.
 */
function contentSecurityPolicy(): string {
  const isDev = process.env.NODE_ENV !== "production";
  let identityProvider = "";
  try {
    identityProvider = process.env.OIDC_ISSUER ? ` ${new URL(process.env.OIDC_ISSUER).origin}` : "";
  } catch {
    // Invalid issuer: config validation fails loudly elsewhere; keep the strictest policy here.
  }
  return [
    "default-src 'self'",
    // Next.js inline bootstrap scripts; 'unsafe-eval' only for the dev overlay.
    `script-src 'self' 'unsafe-inline'${isDev ? " 'unsafe-eval'" : ""}`,
    "style-src 'self' 'unsafe-inline'",
    "img-src 'self' data:",
    "font-src 'self'",
    "connect-src 'self'",
    "frame-ancestors 'none'",
    `form-action 'self'${identityProvider}`,
    "base-uri 'self'",
    "object-src 'none'",
  ].join("; ");
}

/**
 * Runs for every page request. Sets the CSP and, as a fast path for unauthenticated navigation to
 * portal pages, starts login when there is no session cookie. The redirect is a convenience only;
 * pages, server actions and the API all re-check authorization.
 */
export function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;
  let response: NextResponse;
  if (PORTAL.test(pathname) && !request.cookies.has("ragis_session")) {
    const login = new URL("/api/auth/login", request.url);
    login.searchParams.set("returnTo", pathname + search);
    response = NextResponse.redirect(login);
  } else {
    response = NextResponse.next();
  }
  response.headers.set("Content-Security-Policy", contentSecurityPolicy());
  return response;
}

export const config = {
  // Pages only: API routes return JSON or redirects, and static assets need no CSP.
  matcher: ["/((?!api/|_next/static|_next/image|favicon.ico).*)"],
};
