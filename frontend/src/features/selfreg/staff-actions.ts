"use server";

import { refresh } from "next/cache";
import { redirect } from "next/navigation";
import type { components } from "@/api/schema";
import { optionalText, problemToFormState, text, type FormState } from "@/lib/forms";
import { api, ApiError, unwrap } from "@/server/api";
import { requireUser } from "@/server/auth";

type Details = components["schemas"]["DetailsRequest"];

function failure(e: unknown): FormState {
  if (e instanceof ApiError) return problemToFormState(e.problem);
  throw e;
}

export async function generateQr(facilityId: string): Promise<FormState> {
  await requireUser("hotel");
  try {
    const client = await api();
    unwrap(await client.POST("/api/v1/facilities/{facilityId}/registration-link", { params: { path: { facilityId } } }));
    refresh();
    return { status: "success", message: "New QR code created. Earlier printed codes no longer work." };
  } catch (e) {
    return failure(e);
  }
}

export async function revokeQr(facilityId: string, _prev: FormState, form: FormData): Promise<FormState> {
  await requireUser("hotel");
  try {
    const client = await api();
    const result = await client.POST("/api/v1/facilities/{facilityId}/registration-link/revoke", {
      params: { path: { facilityId } }, body: { reason: text(form, "reason") },
    });
    const response: Response = result.response;
    if (!response.ok) {
      const problem = ((result as { error?: unknown }).error ?? {}) as object;
      throw new ApiError(response.status, { ...problem, status: response.status });
    }
    refresh();
    return { status: "success", message: "QR code revoked. Guests can no longer register with it." };
  } catch (e) {
    return failure(e);
  }
}

function details(form: FormData): Details {
  return {
    documentType: text(form, "documentType") as Details["documentType"],
    issuingCountry: text(form, "issuingCountry"),
    documentNumber: text(form, "documentNumber"),
    givenNames: optionalText(form, "givenNames"),
    surname: text(form, "surname"),
    dateOfBirth: text(form, "dateOfBirth"),
    sex: text(form, "sex") as Details["sex"],
    nationality: text(form, "nationality"),
    phone: optionalText(form, "phone"),
    email: optionalText(form, "email"),
  };
}

/** Reception has checked the document: register (or link) the guest, then open the guest record. */
export async function acceptArrival(facilityId: string, id: string, version: number, _prev: FormState,
  form: FormData): Promise<FormState> {
  await requireUser("hotel");
  let target: string;
  try {
    const client = await api();
    const accepted = unwrap(await client.POST("/api/v1/facilities/{facilityId}/self-registrations/{id}/accept", {
      params: { path: { facilityId, id } }, body: { version, details: details(form) },
    }));
    const params = new URLSearchParams({ registered: accepted.guestCreated ? "CREATED" : "LINKED_EXISTING" });
    if (accepted.verificationOutcome) params.set("attempt", accepted.verificationOutcome);
    target = `/hotel/facilities/${facilityId}/guests/${accepted.guestId}?${params}`;
  } catch (e) {
    return failure(e);
  }
  redirect(target);
}

export async function rejectArrival(facilityId: string, id: string, version: number, _prev: FormState,
  form: FormData): Promise<FormState> {
  await requireUser("hotel");
  try {
    const client = await api();
    unwrap(await client.POST("/api/v1/facilities/{facilityId}/self-registrations/{id}/reject", {
      params: { path: { facilityId, id } }, body: { version, reason: text(form, "reason") },
    }));
  } catch (e) {
    return failure(e);
  }
  redirect(`/hotel/facilities/${facilityId}/arrivals?done=rejected`);
}
