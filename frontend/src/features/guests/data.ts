import "server-only";
import { notFound } from "next/navigation";
import type { components } from "@/api/schema";
import { api, ApiError, unwrap } from "@/server/api";

export type GuestView = components["schemas"]["GuestView"];
export type GuestSummary = components["schemas"]["GuestSummary"];
export type GuestPage = components["schemas"]["PageResponseGuestSummary"];
export type WorkplaceView = components["schemas"]["WorkplaceView"];
export type CountryView = components["schemas"]["CountryView"];
export type VerificationRecordView = components["schemas"]["VerificationRecordView"];
export type DocumentType = NonNullable<GuestView["documentType"]>;
export type Sex = NonNullable<GuestView["sex"]>;

export const DOCUMENT_TYPES: { value: DocumentType; label: string }[] = [
  { value: "NATIONAL_ID", label: "National ID card" },
  { value: "PASSPORT", label: "Passport" },
  { value: "RESIDENCE_PERMIT", label: "Residence permit" },
  { value: "REFUGEE_ID", label: "Refugee ID" },
];

export function documentLabel(type: string | undefined): string {
  return DOCUMENT_TYPES.find((d) => d.value === type)?.label ?? "Document";
}

/** Outside the user's scope and missing look the same: both render the not-found page. */
async function orNotFound<T>(load: () => Promise<T>): Promise<T> {
  try {
    return await load();
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) notFound();
    throw e;
  }
}

export async function getWorkplaces(): Promise<WorkplaceView[]> {
  const client = await api();
  return unwrap(await client.GET("/api/v1/workplaces"));
}

export async function getWorkplace(facilityId: string): Promise<WorkplaceView> {
  const workplace = (await getWorkplaces()).find((w) => w.facilityId === facilityId);
  if (!workplace) notFound();
  return workplace;
}

export async function searchGuests(facilityId: string, name: string | undefined, page: number): Promise<GuestPage> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{facilityId}/guests", {
    params: { path: { facilityId }, query: { name: name || undefined, page, size: 20 } },
  })));
}

export type GuestSearch = { page: GuestPage; limited?: undefined } | { page?: undefined; limited: string };

/** Search that turns the per-user rate limit (HTTP 429) into a message for the page. */
export async function searchGuestsWithinLimit(facilityId: string, name: string | undefined, page: number): Promise<GuestSearch> {
  try {
    return { page: await searchGuests(facilityId, name, page) };
  } catch (e) {
    if (e instanceof ApiError && e.status === 429) {
      return { limited: e.problem.detail ?? "Too many searches. Try again later." };
    }
    throw e;
  }
}

export async function getGuest(facilityId: string, guestId: string): Promise<GuestView> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{facilityId}/guests/{guestId}", {
    params: { path: { facilityId, guestId } },
  })));
}

export async function getVerifications(facilityId: string, guestId: string): Promise<VerificationRecordView[]> {
  const client = await api();
  return unwrap(await client.GET("/api/v1/facilities/{facilityId}/guests/{guestId}/verifications", {
    params: { path: { facilityId, guestId } },
  }));
}

export async function getCountries(): Promise<CountryView[]> {
  const client = await api();
  return unwrap(await client.GET("/api/v1/reference/countries"));
}
