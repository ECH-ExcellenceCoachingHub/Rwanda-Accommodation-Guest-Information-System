import type { NextConfig } from "next";

const isProd = process.env.NODE_ENV === "production";

/**
 * Cache Components and partial prefetching are deliberately OFF: every authenticated page renders
 * per request and no session-derived data is cached on the server or in the browser
 * (docs/architecture/decisions/0003-frontend-bff-and-no-caching.md).
 */
// Environment-independent headers. The Content-Security-Policy depends on the identity provider's
// origin and is set at runtime in src/proxy.ts.
const securityHeaders = [
  { key: "X-Content-Type-Options", value: "nosniff" },
  // same-origin, not no-referrer: with no-referrer browsers send "Origin: null" on our own form
  // POSTs, which defeats the Origin check that protects sign-out from CSRF.
  { key: "Referrer-Policy", value: "same-origin" },
  { key: "X-Frame-Options", value: "DENY" },
  { key: "Permissions-Policy", value: "camera=(self), microphone=(), geolocation=(self)" },
  ...(isProd ? [{ key: "Strict-Transport-Security", value: "max-age=63072000; includeSubDomains" }] : []),
];

const nextConfig: NextConfig = {
  cacheComponents: false,
  output: "standalone",
  poweredByHeader: false,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
  async headers() {
    return [{ source: "/:path*", headers: securityHeaders }];
  },
};

export default nextConfig;
