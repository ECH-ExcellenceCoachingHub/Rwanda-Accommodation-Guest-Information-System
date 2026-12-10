"use client";

import { useActionState } from "react";
import { TextAreaField } from "@/components/ui/Field";
import { FormMessage, SubmitButton } from "@/components/ui/FormBits";
import { initialFormState, type FormState } from "@/lib/forms";
import type { components } from "@/api/schema";
import { amendReport, submitReport } from "./actions";

type FiguresDto = components["schemas"]["FiguresDto"];

export function SubmitReportForm({ facilityId, date, reviewed }: { facilityId: string; date: string; reviewed: FiguresDto }) {
  const [state, action] = useActionState<FormState, FormData>(submitReport.bind(null, facilityId, date, reviewed), initialFormState);
  return (
    <form action={action} className="space-y-4">
      <FormMessage state={state} />
      <TextAreaField label="Note (optional)" id="report-note" name="note" maxLength={500} rows={2} error={state.fieldErrors?.note} />
      <SubmitButton pendingLabel="Submitting…">I reviewed these figures: submit report</SubmitButton>
    </form>
  );
}

export function AmendReportForm({ facilityId, date, expectedRevision, reviewed }: {
  facilityId: string; date: string; expectedRevision: number; reviewed: FiguresDto;
}) {
  const [state, action] = useActionState<FormState, FormData>(
    amendReport.bind(null, facilityId, date, expectedRevision, reviewed), initialFormState);
  return (
    <form action={action} className="space-y-4">
      <FormMessage state={state} />
      <TextAreaField label="Reason for the amendment" id="amend-reason" name="reason" required minLength={5} maxLength={500}
        rows={2} error={state.fieldErrors?.reason} />
      <SubmitButton pendingLabel="Submitting…">Submit amendment</SubmitButton>
    </form>
  );
}
