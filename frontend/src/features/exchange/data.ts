import "server-only";
import { notFound } from "next/navigation";
import type { components } from "@/api/schema";
import { api, ApiError, unwrap } from "@/server/api";

export type RequestView = components["schemas"]["InformationRequestView"];
export type RequestDetail = components["schemas"]["InformationRequestDetailView"];
export type RequestPage = components["schemas"]["PageResponseInformationRequestView"];
export type Delivery = components["schemas"]["DeliveryView"];
export type Category = NonNullable<RequestView["category"]>;

export const CATEGORIES: { value: Category; label: string; description: string }[] = [
  {
    value: "GUEST_STAY_HISTORY",
    label: "Guest stay history",
    description: "Stays of one person, identified by an identity document, at facilities within the reviewer's jurisdiction.",
  },
  {
    value: "FACILITY_STAY_RECORDS",
    label: "Facility stay records",
    description: "Stay-level records of one facility (dates, rooms, nights, guest nationality) without guest identity.",
  },
];

export const categoryLabel = (c?: string) => CATEGORIES.find((x) => x.value === c)?.label ?? c ?? "—";

async function orNotFound<T>(load: () => Promise<T>): Promise<T> {
  try {
    return await load();
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) notFound();
    throw e;
  }
}

export async function getMyRequests(page: number): Promise<RequestPage> {
  const client = await api();
  return unwrap(await client.GET("/api/v1/information-requests/mine", { params: { query: { page, size: 20 } } }));
}

export async function getReviewQueue(): Promise<RequestView[]> {
  const client = await api();
  return unwrap(await client.GET("/api/v1/information-requests/review-queue"));
}

export async function getAllRequests(page: number): Promise<RequestPage> {
  const client = await api();
  return unwrap(await client.GET("/api/v1/information-requests", { params: { query: { page, size: 25 } } }));
}

export async function getRequest(id: string): Promise<RequestDetail> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/information-requests/{id}", { params: { path: { id } } })));
}

/** Fetching the data is itself an access that the API logs. */
export async function getDelivery(id: string): Promise<Delivery | { unavailable: string }> {
  const client = await api();
  try {
    return unwrap(await client.GET("/api/v1/information-requests/{id}/data", { params: { path: { id } } }));
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) notFound();
    if (e instanceof ApiError && e.status === 422) return { unavailable: e.problem.detail ?? "The data is not available." };
    throw e;
  }
}
