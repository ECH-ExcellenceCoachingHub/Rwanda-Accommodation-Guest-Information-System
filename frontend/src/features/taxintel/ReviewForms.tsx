"use client";

import { useActionState } from "react";
import { SelectField, TextAreaField } from "@/components/ui/Field";
import { FormMessage, SubmitButton } from "@/components/ui/FormBits";
import { initialFormState, type FormState } from "@/lib/forms";
import { addReviewNote, openReview, submitOutcome } from "./actions";

type Option = { value: string; label: string };

export function OpenReviewButton({ businessId, period }: { businessId: string; period: string }) {
  const [state, action] = useActionState<FormState>(openReview.bind(null, businessId, period), initialFormState);
  return (
    <form action={action}>
      <FormMessage state={state} />
      <SubmitButton variant="secondary" pendingLabel="Opening…">Open review</SubmitButton>
    </form>
  );
}

export function NoteForm({ id }: { id: string }) {
  const [state, action] = useActionState<FormState, FormData>(addReviewNote.bind(null, id), initialFormState);
  return (
    <form action={action} className="space-y-3">
      <FormMessage state={state} />
      <TextAreaField label="Add a note" id="review-note" name="body" required minLength={3} maxLength={2000} rows={2}
        error={state.fieldErrors?.body} />
      <SubmitButton variant="secondary">Add note</SubmitButton>
    </form>
  );
}

export function OutcomeForm({ id, version, step, outcomes, proposed }: {
  id: string; version: number; step: "proposal" | "decision"; outcomes: readonly Option[]; proposed?: string;
}) {
  const [state, action] = useActionState<FormState, FormData>(submitOutcome.bind(null, id, version, step), initialFormState);
  return (
    <form action={action} className="space-y-3">
      <FormMessage state={state} />
      <SelectField label={step === "proposal" ? "Proposed outcome" : "Confirmed outcome"} id={`${step}-outcome`} name="outcome"
        required defaultValue={proposed ?? ""} error={state.fieldErrors?.outcome}>
        <option value="" disabled>Choose…</option>
        {outcomes.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
      </SelectField>
      <TextAreaField label={step === "proposal" ? "Justification" : "Decision note"} id={`${step}-text`} name="text" required
        minLength={3} maxLength={2000} rows={3} error={state.fieldErrors?.text} />
      <SubmitButton pendingLabel="Saving…">{step === "proposal" ? "Propose outcome" : "Confirm outcome"}</SubmitButton>
    </form>
  );
}
