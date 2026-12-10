import "server-only";
import type { components } from "@/api/schema";
import { api, unwrap } from "@/server/api";

export type AuditPage = components["schemas"]["PageResponseAuditLogView"];
export type AuditFilter = { action?: string; resourceType?: string; outcome?: string; page?: number };

export async function searchAudit(filter: AuditFilter): Promise<AuditPage> {
  const client = await api();
  return unwrap(await client.GET("/api/v1/audit/logs", {
    params: { query: { action: filter.action, resourceType: filter.resourceType, outcome: filter.outcome, page: filter.page ?? 0, size: 50 } },
  }));
}
