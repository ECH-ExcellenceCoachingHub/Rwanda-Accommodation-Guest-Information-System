import "server-only";
import { notFound } from "next/navigation";
import type { components } from "@/api/schema";
import { api, ApiError, unwrap } from "@/server/api";

export type FiguresDto = components["schemas"]["FiguresDto"];
export type PreviewView = components["schemas"]["PreviewView"];
export type ReportView = components["schemas"]["ReportView"];
export type DayView = components["schemas"]["DayView"];
export type ComplianceView = components["schemas"]["ComplianceView"];

/** Row labels of a daily report, in the order the API defines them. */
export const FIGURE_LABELS: { key: keyof FiguresDto; label: string; hint: string }[] = [
  { key: "newRegistrations", label: "New guest registrations", hint: "Guests registered here for the first time" },
  { key: "checkIns", label: "Check-ins", hint: "Stays that started this day" },
  { key: "checkOuts", label: "Check-outs", hint: "Stays that ended this day" },
  { key: "activeStays", label: "Active stays", hint: "Guests in house at midnight" },
  { key: "occupiedRooms", label: "Occupied rooms", hint: "At midnight" },
  { key: "availableRooms", label: "Available rooms", hint: "Rooms in service minus occupied" },
  { key: "roomNights", label: "Room-nights", hint: "Rooms occupied overnight plus day-use rooms" },
  { key: "cancelledStays", label: "Cancelled (voided) stays", hint: "Voided this day" },
  { key: "corrections", label: "Corrections", hint: "Stay time corrections this day" },
  { key: "outstandingVerifications", label: "Outstanding verifications", hint: "In-house guests not confirmed by an identity service" },
];

async function orNotFound<T>(load: () => Promise<T>): Promise<T> {
  try {
    return await load();
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) notFound();
    throw e;
  }
}

export async function getCalendar(facilityId: string, from: string, to: string): Promise<DayView[]> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{facilityId}/daily-reports", {
    params: { path: { facilityId }, query: { from, to } },
  })));
}

export async function getPreview(facilityId: string, date: string): Promise<PreviewView> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/facilities/{facilityId}/daily-reports/{date}", {
    params: { path: { facilityId, date } },
  })));
}

export async function getCompliance(from: string, to: string): Promise<ComplianceView[]> {
  const client = await api();
  return unwrap(await client.GET("/api/v1/reporting/compliance", { params: { query: { from, to } } }));
}

export async function getFacilityReports(facilityId: string, from: string, to: string): Promise<ReportView[]> {
  const client = await api();
  return orNotFound(async () => unwrap(await client.GET("/api/v1/reporting/facilities/{facilityId}/reports", {
    params: { path: { facilityId }, query: { from, to } },
  })));
}
