import "server-only";
import { notFound } from "next/navigation";
import type { components } from "@/api/schema";
import { api, ApiError, unwrap } from "@/server/api";

export type BusinessMonth = components["schemas"]["BusinessMonthView"];
export type Review = components["schemas"]["ReviewView"];
export type ReviewDetail = components["schemas"]["ReviewDetailView"];

export const OUTCOMES = [
  { value: "NO_ISSUE", label: "No issue" },
  { value: "EXPLAINED", label: "Difference explained" },
  { value: "DISCREPANCY_CONFIRMED", label: "Discrepancy confirmed" },
  { value: "REFERRED", label: "Referred for audit" },
] as const;

async function orNotFound<T>(load: () => Promise<T>): Promise<T> {
  try {
    return await load();
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) notFound();
    throw e;
  }
}

export async function getOverview(month: string): Promise<BusinessMonth[]> {
  const client = await api();
  return unwrap(await client.GET("/api/v1/tax-intelligence/overview", { params: { query: { month } } }));
}

export async function getTrend(businessId: string, months: number): Promise<BusinessMonth[]> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/tax-intelligence/businesses/{businessId}/trend", {
    params: { path: { businessId }, query: { months } },
  })));
}

export async function getReviews(closed: boolean): Promise<Review[]> {
  const client = await api();
  return unwrap(await client.GET("/api/v1/tax-intelligence/reviews", { params: { query: { closed } } }));
}

export async function getReview(id: string): Promise<ReviewDetail> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/tax-intelligence/reviews/{id}", { params: { path: { id } } })));
}
