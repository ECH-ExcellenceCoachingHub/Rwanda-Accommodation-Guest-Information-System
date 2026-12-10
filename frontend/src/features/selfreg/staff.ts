import "server-only";
import { notFound } from "next/navigation";
import QRCode from "qrcode";
import type { components } from "@/api/schema";
import { api, ApiError, unwrap } from "@/server/api";
import { config } from "@/server/config";

export type QueueItem = components["schemas"]["QueueItemView"];
export type QueuePage = components["schemas"]["PageResponseQueueItemView"];
export type LinkHistory = components["schemas"]["LinkHistoryView"];
export type QueueStatus = NonNullable<QueueItem["status"]>;
export const QUEUE_STATUSES: QueueStatus[] = ["PENDING", "ACCEPTED", "REJECTED", "EXPIRED"];

async function orNotFound<T>(load: () => Promise<T>): Promise<T> {
  try {
    return await load();
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) notFound();
    throw e;
  }
}

export type QrLink = { url: string; svg: string; createdAt?: string };

/** The facility's active QR link with its printable code, or null when there is none. */
export async function getQrLink(facilityId: string): Promise<QrLink | null> {
  const client = await api();
  const result = await client.GET("/api/v1/facilities/{facilityId}/registration-link", { params: { path: { facilityId } } });
  if (result.response.status === 204) return null;
  const link = await orNotFound(async () => unwrap(result));
  const url = `${config().APP_BASE_URL}/register/${link.token}`;
  const svg = await QRCode.toString(url, { type: "svg", errorCorrectionLevel: "M", margin: 2, color: { dark: "#0b1b33", light: "#ffffff" } });
  return { url, svg, createdAt: link.createdAt };
}

export async function getQrHistory(facilityId: string): Promise<LinkHistory[]> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{facilityId}/registration-link/history", {
    params: { path: { facilityId } },
  })));
}

export async function getQueue(facilityId: string, status: QueueStatus, page: number): Promise<QueuePage> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{facilityId}/self-registrations", {
    params: { path: { facilityId }, query: { status, page, size: 25 } },
  })));
}

export async function getPendingCount(facilityId: string): Promise<number> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{facilityId}/self-registrations/pending-count", {
    params: { path: { facilityId } },
  })).pending ?? 0);
}

export async function getArrival(facilityId: string, id: string): Promise<QueueItem> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{facilityId}/self-registrations/{id}", {
    params: { path: { facilityId, id } },
  })));
}
