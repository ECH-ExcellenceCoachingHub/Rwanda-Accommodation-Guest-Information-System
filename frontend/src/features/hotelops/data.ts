import "server-only";
import { notFound } from "next/navigation";
import type { components } from "@/api/schema";
import { api, ApiError, unwrap } from "@/server/api";

export type RoomView = components["schemas"]["RoomView"];
export type RoomCategoryView = components["schemas"]["RoomCategoryView"];
export type StayView = components["schemas"]["StayView"];
export type StayDetailView = components["schemas"]["StayDetailView"];
export type StayPage = components["schemas"]["PageResponseStayView"];
export type OccupancyView = components["schemas"]["OccupancyView"];
export type StayStatus = NonNullable<StayView["status"]>;
export type StayPurpose = NonNullable<StayView["purpose"]>;

export const STAY_STATUSES: StayStatus[] = ["IN_HOUSE", "CHECKED_OUT", "VOIDED"];

export const STAY_PURPOSES: { value: StayPurpose; label: string }[] = [
  { value: "TOURISM", label: "Tourism / leisure" },
  { value: "BUSINESS", label: "Business" },
  { value: "CONFERENCE", label: "Conference / event" },
  { value: "VISITING_FAMILY", label: "Visiting family or friends" },
  { value: "TRANSIT", label: "Transit" },
  { value: "OTHER", label: "Other" },
];

export function purposeLabel(purpose: string | undefined): string {
  return STAY_PURPOSES.find((p) => p.value === purpose)?.label ?? "—";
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

export async function getRooms(facilityId: string): Promise<RoomView[]> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{facilityId}/rooms", {
    params: { path: { facilityId } },
  })));
}

export async function getRoomCategories(facilityId: string): Promise<RoomCategoryView[]> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{facilityId}/room-categories", {
    params: { path: { facilityId } },
  })));
}

export async function getOccupancy(facilityId: string): Promise<OccupancyView> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{facilityId}/occupancy", {
    params: { path: { facilityId } },
  })));
}

export async function listStays(facilityId: string, filter: { status?: StayStatus; guestId?: string }, page: number,
  size = 25): Promise<StayPage> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{facilityId}/stays", {
    params: { path: { facilityId }, query: { status: filter.status, guestId: filter.guestId, page, size } },
  })));
}

export async function getStay(facilityId: string, stayId: string): Promise<StayDetailView> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{facilityId}/stays/{stayId}", {
    params: { path: { facilityId, stayId } },
  })));
}
