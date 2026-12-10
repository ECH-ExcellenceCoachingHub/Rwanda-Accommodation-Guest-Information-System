import "server-only";
import { z } from "zod";

/**
 * Server configuration, validated at first use. A missing or malformed value stops the server
 * instead of running with an insecure default.
 */
const schema = z.object({
  APP_BASE_URL: z.url(),
  RAGIS_API_BASE_URL: z.url(),
  OIDC_ISSUER: z.url(),
  OIDC_CLIENT_ID: z.string().min(1),
  OIDC_CLIENT_SECRET: z.string().min(16),
  REDIS_URL: z.string().regex(/^rediss?:\/\//, "must be a redis:// or rediss:// URL"),
  /** base64-encoded 32-byte key for AES-256-GCM session encryption */
  SESSION_ENCRYPTION_KEY: z
    .string()
    .refine((v) => Buffer.from(v, "base64").length === 32, "must be 32 bytes, base64-encoded"),
  SESSION_IDLE_SECONDS: z.coerce.number().int().positive().default(1800),
  SESSION_ABSOLUTE_SECONDS: z.coerce.number().int().positive().default(36000),
});

export type ServerConfig = z.infer<typeof schema>;

let cached: ServerConfig | undefined;

export function config(): ServerConfig {
  if (!cached) {
    const env = { ...process.env };
    // On Render the API is a private service whose address arrives as "host:port".
    if (!env.RAGIS_API_BASE_URL && env.RAGIS_API_HOSTPORT) env.RAGIS_API_BASE_URL = `http://${env.RAGIS_API_HOSTPORT}`;
    // The web client secret is shared with Keycloak's realm import through one generated value.
    if (!env.OIDC_CLIENT_SECRET && env.RAGIS_WEB_CLIENT_SECRET) env.OIDC_CLIENT_SECRET = env.RAGIS_WEB_CLIENT_SECRET;
    const parsed = schema.safeParse(env);
    if (!parsed.success) {
      const fields = parsed.error.issues.map((i) => `${i.path.join(".")}: ${i.message}`).join("; ");
      throw new Error(`Invalid RAGIS web configuration - ${fields}`);
    }
    cached = parsed.data;
  }
  return cached;
}

export const isSecureDeployment = () => config().APP_BASE_URL.startsWith("https://");
