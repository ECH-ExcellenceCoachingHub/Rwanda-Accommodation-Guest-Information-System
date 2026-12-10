import "server-only";
import { notFound } from "next/navigation";
import type { components } from "@/api/schema";
import { api, ApiError, unwrap } from "@/server/api";

export type FacilityView = components["schemas"]["FacilityView"];
export type FacilityPage = components["schemas"]["PageResponseFacilityView"];
export type LicenseView = components["schemas"]["LicenseView"];
export type StaffView = components["schemas"]["StaffView"];
export type StatusChangeView = components["schemas"]["StatusChangeView"];
export type DistrictView = components["schemas"]["DistrictView"];
export type CategoryView = components["schemas"]["CategoryView"];
export type BusinessView = components["schemas"]["BusinessView"];
export type StatusCounts = components["schemas"]["StatusCounts"];

export { FACILITY_STATUSES, type FacilitySearch, type FacilityStatus } from "./search";
import type { FacilitySearch } from "./search";

export async function searchFacilities(search: FacilitySearch): Promise<FacilityPage> {
  const client = await api();
  return unwrap(await client.GET("/api/v1/facilities", {
    params: {
      query: {
        q: search.q || undefined,
        districtCode: search.districtCode || undefined,
        provinceCode: search.provinceCode || undefined,
        status: search.status,
        categoryCode: search.categoryCode || undefined,
        page: search.page ?? 0,
        size: 20,
        sort: ["name,asc"],
      },
    },
  }));
}

/** Out-of-scope facilities come back as 404 from the API and render the not-found page. */
async function orNotFound<T>(load: () => Promise<T>): Promise<T> {
  try {
    return await load();
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) notFound();
    throw e;
  }
}

export async function getFacility(id: string): Promise<FacilityView> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{id}", { params: { path: { id } } })));
}

export async function getLicenses(id: string): Promise<LicenseView[]> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{id}/licenses", { params: { path: { id } } })));
}

export async function getStatusHistory(id: string): Promise<StatusChangeView[]> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{id}/status-history", { params: { path: { id } } })));
}

/** Staff are visible only to facility managers and platform administrators; others get null. */
export async function getStaff(id: string): Promise<StaffView[] | null> {
  const client = await api();
  try {
    return unwrap(await client.GET("/api/v1/facilities/{id}/staff", { params: { path: { id } } }));
  } catch (e) {
    if (e instanceof ApiError && (e.status === 403 || e.status === 404)) return null;
    throw e;
  }
}

export async function getDistricts(): Promise<DistrictView[]> {
  const client = await api();
  return unwrap(await client.GET("/api/v1/reference/districts"));
}

export async function getCategories(): Promise<CategoryView[]> {
  const client = await api();
  return unwrap(await client.GET("/api/v1/reference/facility-categories"));
}

export async function getMyBusinesses(): Promise<BusinessView[]> {
  const client = await api();
  const page = unwrap(await client.GET("/api/v1/businesses", {
    params: { query: { page: 0, size: 100, sort: ["legalName,asc"] } },
  }));
  return page.items ?? [];
}

export async function getBusiness(id: string): Promise<BusinessView> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/businesses/{id}", { params: { path: { id } } })));
}

/** Provinces derived from the district reference list (code, name). */
export function provincesOf(districts: DistrictView[]): { code: string; name: string }[] {
  const map = new Map<string, string>();
  for (const d of districts) if (d.provinceCode && d.provinceName) map.set(d.provinceCode, d.provinceName);
  return [...map.entries()].map(([code, name]) => ({ code, name })).sort((a, b) => a.code.localeCompare(b.code));
}

export async function getStatusCounts(): Promise<StatusCounts> {
  const client = await api();
  return unwrap(await client.GET("/api/v1/facilities/statistics"));
}
