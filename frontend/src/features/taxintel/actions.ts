"use server";

import { refresh } from "next/cache";
import { redirect } from "next/navigation";
import type { components } from "@/api/schema";
import { problemToFormState, text, type FormState } from "@/lib/forms";
import { api, ApiError, unwrap } from "@/server/api";
import { requireUser } from "@/server/auth";

type Outcome = components["schemas"]["OutcomeRequest"]["outcome"];

function failure(e: unknown): FormState {
  if (e instanceof ApiError) return problemToFormState(e.problem);
  throw e;
}

export async function openReview(businessId: string, period: string): Promise<FormState> {
  await requireUser("rra");
  let id: string | undefined;
  try {
    const client = await api();
    id = unwrap(await client.POST("/api/v1/tax-intelligence/reviews", { body: { businessId, period } })).id;
  } catch (e) {
    return failure(e);
  }
  redirect(`/rra/tax/reviews/${id}?done=opened`);
}

export async function addReviewNote(id: string, _prev: FormState, form: FormData): Promise<FormState> {
  await requireUser("rra");
  try {
    const client = await api();
    unwrap(await client.POST("/api/v1/tax-intelligence/reviews/{id}/notes", { params: { path: { id } }, body: { body: text(form, "body") } }));
    refresh();
    return { status: "success", message: "Note added." };
  } catch (e) {
    return failure(e);
  }
}

export async function submitOutcome(id: string, version: number, step: "proposal" | "decision", _prev: FormState,
  form: FormData): Promise<FormState> {
  await requireUser("rra");
  try {
    const client = await api();
    const body = { version, outcome: text(form, "outcome") as Outcome, text: text(form, "text") };
    if (step === "proposal") {
      unwrap(await client.POST("/api/v1/tax-intelligence/reviews/{id}/proposal", { params: { path: { id } }, body }));
    } else {
      unwrap(await client.POST("/api/v1/tax-intelligence/reviews/{id}/decision", { params: { path: { id } }, body }));
    }
  } catch (e) {
    return failure(e);
  }
  redirect(`/rra/tax/reviews/${id}?done=${step}`);
}
