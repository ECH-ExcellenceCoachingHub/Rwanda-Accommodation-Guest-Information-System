"use server";

import { redirect } from "next/navigation";
import type { components } from "@/api/schema";
import { optionalText, problemToFormState, text, type FormState } from "@/lib/forms";
import { api, ApiError, unwrap } from "@/server/api";
import { requireUser } from "@/server/auth";

type FiguresDto = components["schemas"]["FiguresDto"];

function failure(e: unknown): FormState {
  if (e instanceof ApiError) return problemToFormState(e.problem);
  throw e;
}

/** Submits exactly the figures the user reviewed; the API refuses them if the records changed meanwhile. */
export async function submitReport(facilityId: string, date: string, reviewed: FiguresDto, _prev: FormState,
  form: FormData): Promise<FormState> {
  await requireUser("hotel");
  try {
    const client = await api();
    unwrap(await client.POST("/api/v1/facilities/{facilityId}/daily-reports/{date}", {
      params: { path: { facilityId, date } }, body: { reviewed, note: optionalText(form, "note") },
    }));
  } catch (e) {
    return failure(e);
  }
  redirect(`/hotel/facilities/${facilityId}/reports/${date}?done=submitted`);
}

export async function amendReport(facilityId: string, date: string, expectedRevision: number, reviewed: FiguresDto,
  _prev: FormState, form: FormData): Promise<FormState> {
  await requireUser("hotel");
  try {
    const client = await api();
    unwrap(await client.POST("/api/v1/facilities/{facilityId}/daily-reports/{date}/amendments", {
      params: { path: { facilityId, date } }, body: { expectedRevision, reviewed, reason: text(form, "reason") },
    }));
  } catch (e) {
    return failure(e);
  }
  redirect(`/hotel/facilities/${facilityId}/reports/${date}?done=amended`);
}
