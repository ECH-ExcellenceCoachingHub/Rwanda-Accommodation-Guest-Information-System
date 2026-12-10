import type { components } from "@/api/schema";

/** Facility search parameters, parsed defensively from the URL (pure: safe on client and server). */

export type FacilityStatus = NonNullable<components["schemas"]["FacilityView"]["status"]>;

export const FACILITY_STATUSES: FacilityStatus[] = ["PENDING_VERIFICATION", "ACTIVE", "SUSPENDED", "REJECTED", "CLOSED"];

export type FacilitySearch = {
  q?: string;
  districtCode?: string;
  provinceCode?: string;
  status?: FacilityStatus;
  categoryCode?: string;
  page?: number;
};

/** Unknown or malformed values are dropped rather than forwarded to the API. */
export function parseSearch(params: Record<string, string | string[] | undefined>): FacilitySearch {
  const one = (k: string) => (typeof params[k] === "string" ? (params[k] as string) : undefined);
  const status = one("status");
  const page = Number(one("page") ?? 0);
  return {
    q: one("q")?.trim().slice(0, 100) || undefined,
    status: FACILITY_STATUSES.includes(status as FacilityStatus) ? (status as FacilityStatus) : undefined,
    districtCode: one("districtCode")?.match(/^\d{1,4}$/)?.[0],
    provinceCode: one("provinceCode")?.match(/^\d$/)?.[0],
    page: Number.isInteger(page) && page >= 0 ? page : 0,
  };
}
