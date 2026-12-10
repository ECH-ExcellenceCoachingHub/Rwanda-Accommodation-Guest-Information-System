"use server";

import { refresh } from "next/cache";
import { redirect } from "next/navigation";
import { api, ApiError, unwrap } from "@/server/api";
import { portalFor, requireUser } from "@/server/auth";
import { optionalNumber, optionalText, problemToFormState, text, type FormState } from "@/lib/forms";
import type { components } from "@/api/schema";

/**
 * Server actions for the facility registry. Each action re-establishes the signed-in user and lets
 * the RAGIS API make the authorization decision; API problems are returned as form state.
 */

type FacilityProfileRequest = components["schemas"]["FacilityProfileRequest"];
type TinLookupResponse = components["schemas"]["TinLookupResponse"];

export type TinLookupState = FormState & { tin?: string; lookup?: TinLookupResponse };

async function attempt(run: () => Promise<void>): Promise<FormState> {
  try {
    await run();
    return { status: "success" };
  } catch (e) {
    if (e instanceof ApiError) return problemToFormState(e.problem);
    throw e;
  }
}

function profileFrom(form: FormData): FacilityProfileRequest {
  return {
    name: text(form, "name"),
    categoryCode: text(form, "categoryCode"),
    districtCode: text(form, "districtCode"),
    sector: text(form, "sector"),
    cell: optionalText(form, "cell"),
    streetAddress: optionalText(form, "streetAddress"),
    latitude: optionalNumber(form, "latitude"),
    longitude: optionalNumber(form, "longitude"),
    declaredRoomCount: optionalNumber(form, "declaredRoomCount") ?? 0,
    declaredBedCapacity: optionalNumber(form, "declaredBedCapacity") ?? 0,
    managerName: text(form, "managerName"),
    managerPhone: text(form, "managerPhone"),
    managerEmail: optionalText(form, "managerEmail"),
  };
}

export async function lookupTin(_prev: TinLookupState, form: FormData): Promise<TinLookupState> {
  await requireUser("hotel");
  const tin = text(form, "tin");
  if (!/^\d{9}$/.test(tin)) {
    return { status: "error", tin, fieldErrors: { tin: "Enter the 9-digit TIN." } };
  }
  try {
    const client = await api();
    const lookup = unwrap(await client.GET("/api/v1/businesses/tin-lookup", { params: { query: { tin } } }));
    return { status: "success", tin, lookup };
  } catch (e) {
    if (e instanceof ApiError) return { ...problemToFormState(e.problem), tin };
    throw e;
  }
}

export async function registerBusiness(_prev: FormState, form: FormData): Promise<FormState> {
  await requireUser("hotel");
  let businessId: string | undefined;
  const state = await attempt(async () => {
    const client = await api();
    const business = unwrap(await client.POST("/api/v1/businesses", {
      body: {
        tin: text(form, "tin"),
        legalName: optionalText(form, "legalName"),
        tradingName: optionalText(form, "tradingName"),
        contactEmail: optionalText(form, "contactEmail"),
        contactPhone: optionalText(form, "contactPhone"),
        postalAddress: optionalText(form, "postalAddress"),
      },
    }));
    businessId = business.id;
  });
  if (state.status === "success" && businessId) redirect(`/hotel/register/facility?businessId=${businessId}`);
  return state;
}

export async function registerFacility(businessId: string, _prev: FormState, form: FormData): Promise<FormState> {
  await requireUser("hotel");
  let facilityId: string | undefined;
  const state = await attempt(async () => {
    const client = await api();
    const facility = unwrap(await client.POST("/api/v1/businesses/{businessId}/facilities", {
      params: { path: { businessId } },
      body: profileFrom(form),
    }));
    facilityId = facility.id;
  });
  if (state.status === "success" && facilityId) redirect(`/hotel/facilities/${facilityId}?registered=1`);
  return state;
}

export async function updateFacility(facilityId: string, version: number, _prev: FormState, form: FormData): Promise<FormState> {
  await requireUser("hotel");
  const state = await attempt(async () => {
    const client = await api();
    unwrap(await client.PUT("/api/v1/facilities/{id}", {
      params: { path: { id: facilityId } },
      body: { version, profile: profileFrom(form) },
    }));
  });
  if (state.status === "success") redirect(`/hotel/facilities/${facilityId}?updated=1`);
  return state;
}

export async function submitLicense(facilityId: string, _prev: FormState, form: FormData): Promise<FormState> {
  await requireUser("hotel");
  const state = await attempt(async () => {
    const client = await api();
    unwrap(await client.POST("/api/v1/facilities/{id}/licenses", {
      params: { path: { id: facilityId } },
      body: {
        licenseType: text(form, "licenseType"),
        licenseNumber: text(form, "licenseNumber"),
        issuingAuthority: text(form, "issuingAuthority"),
        issuedOn: text(form, "issuedOn"),
        expiresOn: optionalText(form, "expiresOn"),
      },
    }));
  });
  if (state.status === "success") refresh();
  return { ...state, message: state.status === "success" ? "Licence submitted for verification." : state.message };
}

export async function decideLicense(facilityId: string, licenseId: string, _prev: FormState, form: FormData): Promise<FormState> {
  const user = await requireUser();
  const decision = text(form, "decision") as "VERIFIED" | "REJECTED";
  const state = await attempt(async () => {
    const client = await api();
    unwrap(await client.POST("/api/v1/facilities/{id}/licenses/{licenseId}/decision", {
      params: { path: { id: facilityId, licenseId } },
      body: { decision, note: optionalText(form, "note") },
    }));
  });
  // The decided licence leaves the pending queue and its form unmounts, so the confirmation is
  // shown by the page. The path comes from the user's own portal, never from client input.
  const portal = portalFor(user);
  if (state.status === "success" && portal) {
    redirect(`/${portal}/facilities/${facilityId}?${decision === "VERIFIED" ? "licenceVerified" : "licenceRejected"}=1`);
  }
  if (state.status === "success") refresh();
  return { ...state, message: state.status === "success" ? "Decision recorded." : state.message };
}

export async function transitionFacility(facilityId: string, _prev: FormState, form: FormData): Promise<FormState> {
  await requireUser();
  const state = await attempt(async () => {
    const client = await api();
    unwrap(await client.POST("/api/v1/facilities/{id}/status-transitions", {
      params: { path: { id: facilityId } },
      body: {
        targetStatus: text(form, "targetStatus") as components["schemas"]["StatusTransitionRequest"]["targetStatus"],
        reason: text(form, "reason"),
      },
    }));
  });
  if (state.status === "success") refresh();
  return { ...state, message: state.status === "success" ? "Status updated." : state.message };
}

export async function assignStaff(facilityId: string, _prev: FormState, form: FormData): Promise<FormState> {
  await requireUser();
  const state = await attempt(async () => {
    const client = await api();
    unwrap(await client.POST("/api/v1/facilities/{id}/staff", {
      params: { path: { id: facilityId } },
      body: {
        userSubject: text(form, "userSubject"),
        displayName: text(form, "displayName"),
        facilityRole: text(form, "facilityRole") as "FACILITY_MANAGER" | "RECEPTIONIST",
      },
    }));
  });
  if (state.status === "success") refresh();
  return { ...state, message: state.status === "success" ? "Staff member assigned." : state.message };
}

export async function revokeStaff(facilityId: string, assignmentId: string): Promise<FormState> {
  await requireUser();
  const state = await attempt(async () => {
    const client = await api();
    unwrap(await client.POST("/api/v1/facilities/{id}/staff/{assignmentId}/revocation", {
      params: { path: { id: facilityId, assignmentId } },
    }));
  });
  if (state.status === "success") refresh();
  return { ...state, message: state.status === "success" ? "Access revoked." : state.message };
}
