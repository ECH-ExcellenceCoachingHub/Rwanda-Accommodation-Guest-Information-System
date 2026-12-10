"use server";

import { refresh } from "next/cache";
import { redirect } from "next/navigation";
import type { components } from "@/api/schema";
import { optionalText, problemToFormState, text, type FormState } from "@/lib/forms";
import { api, ApiError, unwrap } from "@/server/api";
import { requireUser } from "@/server/auth";

/**
 * Server actions for guest identity. The API decides access (facility assignment) and validity;
 * problems come back as form state. Personal data never leaves the server except in the page the
 * user is entitled to see.
 */

type IdentityRequest = components["schemas"]["IdentityRequest"];
type Attempt = components["schemas"]["VerificationAttemptView"];

export type GuestFormState = FormState & { attempt?: Attempt };

function identityFrom(form: FormData): IdentityRequest {
  return {
    documentType: text(form, "documentType") as IdentityRequest["documentType"],
    issuingCountry: text(form, "issuingCountry"),
    documentNumber: text(form, "documentNumber"),
    givenNames: optionalText(form, "givenNames"),
    surname: text(form, "surname"),
    dateOfBirth: text(form, "dateOfBirth"),
    sex: text(form, "sex") as IdentityRequest["sex"],
    nationality: text(form, "nationality"),
  };
}

function contactFrom(form: FormData) {
  return { phone: optionalText(form, "phone"), email: optionalText(form, "email") };
}

/** Maps nested API field paths ("identity.surname", "contact.phone") onto input names. */
function failure(e: unknown): GuestFormState {
  if (e instanceof ApiError) return problemToFormState(e.problem);
  throw e;
}

export async function registerGuest(facilityId: string, _prev: GuestFormState, form: FormData): Promise<GuestFormState> {
  await requireUser("hotel");
  let target: string | undefined;
  try {
    const client = await api();
    const result = unwrap(await client.POST("/api/v1/facilities/{facilityId}/guests", {
      params: { path: { facilityId } },
      body: { identity: identityFrom(form), contact: contactFrom(form) },
    }));
    const params = new URLSearchParams({ registered: result.outcome ?? "CREATED" });
    if (result.attempt?.outcome) params.set("attempt", result.attempt.outcome);
    target = `/hotel/facilities/${facilityId}/guests/${result.guest?.id}?${params}`;
  } catch (e) {
    return failure(e);
  }
  redirect(target);
}

export async function correctIdentity(facilityId: string, guestId: string, version: number, _prev: GuestFormState,
  form: FormData): Promise<GuestFormState> {
  await requireUser("hotel");
  try {
    const client = await api();
    const result = unwrap(await client.PUT("/api/v1/facilities/{facilityId}/guests/{guestId}/identity", {
      params: { path: { facilityId, guestId } },
      body: {
        version,
        givenNames: optionalText(form, "givenNames"),
        surname: text(form, "surname"),
        dateOfBirth: text(form, "dateOfBirth"),
        sex: text(form, "sex") as IdentityRequest["sex"],
        nationality: text(form, "nationality"),
      },
    }));
    refresh();
    return { status: "success", message: result.attempt?.notice ?? "Details corrected.", attempt: result.attempt };
  } catch (e) {
    return failure(e);
  }
}

export async function reverifyGuest(facilityId: string, guestId: string): Promise<GuestFormState> {
  await requireUser("hotel");
  try {
    const client = await api();
    const result = unwrap(await client.POST("/api/v1/facilities/{facilityId}/guests/{guestId}/verification", {
      params: { path: { facilityId, guestId } },
    }));
    refresh();
    return {
      status: result.attempt?.outcome === "VERIFIED" ? "success" : "error",
      message: result.attempt?.notice ?? "Verification requested.",
      attempt: result.attempt,
    };
  } catch (e) {
    return failure(e);
  }
}

export async function updateGuestContact(facilityId: string, guestId: string, version: number, _prev: GuestFormState,
  form: FormData): Promise<GuestFormState> {
  await requireUser("hotel");
  try {
    const client = await api();
    unwrap(await client.PUT("/api/v1/facilities/{facilityId}/guests/{guestId}/contact", {
      params: { path: { facilityId, guestId } },
      body: { version, contact: contactFrom(form) },
    }));
    refresh();
    return { status: "success", message: "Contact details saved." };
  } catch (e) {
    return failure(e);
  }
}
