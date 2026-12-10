import "server-only";
import { randomUUID } from "node:crypto";
import createClient from "openapi-fetch";
import { redirect } from "next/navigation";
import type { paths } from "@/api/schema";
import { getAccessToken } from "./auth";
import { config } from "./config";

/** RFC 9457 problem returned by the RAGIS API. */
export type Problem = {
  status?: number;
  code?: string;
  detail?: string;
  correlationId?: string;
  errors?: { field: string; message: string }[];
};

export class ApiError extends Error {
  constructor(readonly status: number, readonly problem: Problem) {
    super(problem.detail ?? `RAGIS API error ${status}`);
  }
}

/**
 * Typed RAGIS API client bound to the current user's access token. Server-side only: the token
 * never reaches the browser. A 401 means the session is no longer valid and sends the user to login.
 */
export async function api() {
  const token = await getAccessToken();
  if (!token) redirect("/api/auth/login");
  const client = createClient<paths>({ baseUrl: config().RAGIS_API_BASE_URL });
  client.use({
    onRequest({ request }) {
      request.headers.set("Authorization", `Bearer ${token}`);
      request.headers.set("X-Request-Id", randomUUID());
      return request;
    },
  });
  return client;
}

/** Unwraps an openapi-fetch result, turning API problems into {@link ApiError}. */
export function unwrap<T>(result: { data?: T; error?: unknown; response: Response }): T {
  if (result.response.status === 401) redirect("/api/auth/login");
  if (result.error !== undefined || result.data === undefined) {
    const problem = (result.error ?? {}) as Problem;
    throw new ApiError(result.response.status, { ...problem, status: result.response.status });
  }
  return result.data;
}
