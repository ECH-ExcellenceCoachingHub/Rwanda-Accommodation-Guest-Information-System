import "server-only";
import { randomUUID } from "node:crypto";
import createClient from "openapi-fetch";
import type { paths } from "@/api/schema";
import { ApiError, type Problem } from "./api";
import { config } from "./config";

/**
 * Client for the API's public endpoints (QR self-registration). It sends no credentials, so it
 * can reach nothing that needs a signed-in user.
 */
export function publicApi() {
  const client = createClient<paths>({ baseUrl: config().RAGIS_API_BASE_URL });
  client.use({
    onRequest({ request }) {
      request.headers.set("X-Request-Id", randomUUID());
      return request;
    },
  });
  return client;
}

/** Like `unwrap`, but a 401 is an error here, never a redirect to sign-in. */
export function unwrapPublic<T>(result: { data?: T; error?: unknown; response: Response }): T {
  if (result.error !== undefined || result.data === undefined) {
    const problem = (result.error ?? {}) as Problem;
    throw new ApiError(result.response.status, { ...problem, status: result.response.status });
  }
  return result.data;
}
