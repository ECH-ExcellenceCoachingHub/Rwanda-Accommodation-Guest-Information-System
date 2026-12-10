"use server";

import { redirect } from "next/navigation";
import type { components } from "@/api/schema";
import { optionalText, problemToFormState, text, type FormState } from "@/lib/forms";
import { api, ApiError, unwrap } from "@/server/api";
import { portalFor, requireUser } from "@/server/auth";

type Create = components["schemas"]["CreateInformationRequest"];

function failure(e: unknown): FormState {
  if (e instanceof ApiError) return problemToFormState(e.problem);
  throw e;
}

async function base(): Promise<string> {
  const user = await requireUser();
  const portal = portalFor(user);
  return `/${portal === "admin" || !portal ? "rnp" : portal}/requests`;
}

export async function createRequest(_prev: FormState, form: FormData): Promise<FormState> {
  const path = await base();
  const category = text(form, "category") as Create["category"];
  let target: string;
  try {
    const client = await api();
    let facilityId: string | undefined;
    if (category === "FACILITY_STAY_RECORDS") {
      const code = text(form, "facilityCode").toUpperCase();
      const found = unwrap(await client.GET("/api/v1/facilities", { params: { query: { q: code, size: 5 } } }));
      facilityId = found.items?.find((f) => f.facilityCode === code)?.id;
      if (!facilityId) {
        return { status: "error", message: "Check the highlighted field.",
          fieldErrors: { facilityCode: "No facility with this ID in the registry you can see." } };
      }
    }
    const created = unwrap(await client.POST("/api/v1/information-requests", {
      body: {
        category,
        purpose: text(form, "purpose"),
        legalBasis: text(form, "legalBasis"),
        periodFrom: text(form, "periodFrom"),
        periodTo: text(form, "periodTo"),
        ...(category === "GUEST_STAY_HISTORY" ? {
          documentType: text(form, "documentType") as Create["documentType"],
          issuingCountry: text(form, "issuingCountry").toUpperCase(),
          documentNumber: text(form, "documentNumber"),
        } : { facilityId }),
      },
    }));
    target = `${path}/${created.id}?done=submitted`;
  } catch (e) {
    return failure(e);
  }
  redirect(target);
}

export async function decideRequest(id: string, version: number, _prev: FormState, form: FormData): Promise<FormState> {
  const path = await base();
  try {
    const client = await api();
    unwrap(await client.POST("/api/v1/information-requests/{id}/decision", {
      params: { path: { id } },
      body: { version, approve: text(form, "decision") === "APPROVE", note: optionalText(form, "note") },
    }));
  } catch (e) {
    return failure(e);
  }
  redirect(`${path}/${encodeURIComponent(id)}?done=decided`);
}

export async function withdrawRequest(id: string, version: number): Promise<FormState> {
  const path = await base();
  try {
    const client = await api();
    unwrap(await client.POST("/api/v1/information-requests/{id}/withdraw", { params: { path: { id } }, body: { version } }));
  } catch (e) {
    return failure(e);
  }
  redirect(`${path}/${encodeURIComponent(id)}?done=withdrawn`);
}
