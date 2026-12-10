import { afterEach, describe, expect, it, vi } from "vitest";

const BASE = {
  APP_BASE_URL: "https://ragis-web.example.test",
  OIDC_ISSUER: "https://ragis-auth.example.test/realms/ragis",
  OIDC_CLIENT_ID: "ragis-web",
  REDIS_URL: "redis://ragis-redis:6379",
  SESSION_ENCRYPTION_KEY: Buffer.alloc(32, 7).toString("base64"),
};

describe("server configuration on Render", () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.resetModules();
  });

  it("builds the API URL from the private host:port and shares the web client secret", async () => {
    for (const [k, v] of Object.entries({ ...BASE, RAGIS_API_HOSTPORT: "ragis-api-abcd:8080",
      RAGIS_WEB_CLIENT_SECRET: "generated-secret-value-123456" })) vi.stubEnv(k, v);
    vi.stubEnv("RAGIS_API_BASE_URL", "");
    vi.stubEnv("OIDC_CLIENT_SECRET", "");
    const { config } = await import("./config");
    expect(config().RAGIS_API_BASE_URL).toBe("http://ragis-api-abcd:8080");
    expect(config().OIDC_CLIENT_SECRET).toBe("generated-secret-value-123456");
  });

  it("still fails closed when no secret is configured", async () => {
    for (const [k, v] of Object.entries({ ...BASE, RAGIS_API_BASE_URL: "http://localhost:8080" })) vi.stubEnv(k, v);
    vi.stubEnv("OIDC_CLIENT_SECRET", "");
    vi.stubEnv("RAGIS_WEB_CLIENT_SECRET", "");
    const { config } = await import("./config");
    expect(() => config()).toThrow(/OIDC_CLIENT_SECRET/);
  });
});
