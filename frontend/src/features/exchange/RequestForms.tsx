"use client";

import { useActionState, useState } from "react";
import { SelectField, TextAreaField, TextField } from "@/components/ui/Field";
import { FormMessage, SubmitButton } from "@/components/ui/FormBits";
import { initialFormState, type FormState } from "@/lib/forms";
import { createRequest, decideRequest, withdrawRequest } from "./actions";

type Option = { value: string; label: string; description: string };

const DOCUMENTS = [
  { value: "NATIONAL_ID", label: "National ID card" },
  { value: "PASSPORT", label: "Passport" },
  { value: "RESIDENCE_PERMIT", label: "Residence permit" },
  { value: "REFUGEE_ID", label: "Refugee ID" },
];

export function NewRequestForm({ categories, today, defaultFrom, facilityCode }: {
  categories: Option[]; today: string; defaultFrom: string; facilityCode?: string;
}) {
  const [state, action] = useActionState<FormState, FormData>(createRequest, initialFormState);
  const [category, setCategory] = useState(facilityCode ? "FACILITY_STAY_RECORDS" : categories[0]?.value ?? "");
  const err = (n: string) => state.fieldErrors?.[n];
  const chosen = categories.find((c) => c.value === category);
  return (
    <form action={action} className="space-y-6">
      <FormMessage state={state} />
      <div className="space-y-2">
        <SelectField label="What do you need?" name="category" required value={category} onChange={(e) => setCategory(e.target.value)}
          error={err("category")}>
          {categories.map((c) => <option key={c.value} value={c.value}>{c.label}</option>)}
        </SelectField>
        {chosen && <p className="text-sm text-slate-600">{chosen.description}</p>}
      </div>
      {category === "GUEST_STAY_HISTORY" ? (
        <fieldset className="grid grid-cols-1 gap-4 sm:grid-cols-3">
          <legend className="mb-2 text-sm font-semibold text-navy-900">The person</legend>
          <SelectField label="Document type" name="documentType" required defaultValue="NATIONAL_ID" error={err("documentType")}>
            {DOCUMENTS.map((d) => <option key={d.value} value={d.value}>{d.label}</option>)}
          </SelectField>
          <TextField label="Issuing country (ISO code)" name="issuingCountry" required minLength={3} maxLength={3}
            defaultValue="RWA" error={err("issuingCountry")} hint="e.g. RWA, KEN, COD" />
          <TextField label="Document number" name="documentNumber" required maxLength={40} autoComplete="off"
            spellCheck={false} error={err("documentNumber")} />
        </fieldset>
      ) : (
        <fieldset className="grid grid-cols-1 gap-4 sm:grid-cols-3">
          <legend className="mb-2 text-sm font-semibold text-navy-900">The facility</legend>
          <TextField label="Facility ID" name="facilityCode" required maxLength={20} defaultValue={facilityCode}
            placeholder="e.g. RGF-0000012" error={err("facilityCode") ?? err("facilityId")} />
        </fieldset>
      )}
      <fieldset className="grid grid-cols-1 gap-4 sm:grid-cols-2">
        <legend className="mb-2 text-sm font-semibold text-navy-900">Period</legend>
        <TextField label="From" name="periodFrom" type="date" required max={today} defaultValue={defaultFrom} error={err("periodFrom")} />
        <TextField label="To" name="periodTo" type="date" required defaultValue={today} error={err("periodTo")} />
      </fieldset>
      <fieldset className="space-y-4">
        <legend className="mb-2 text-sm font-semibold text-navy-900">Justification</legend>
        <TextAreaField label="Purpose" name="purpose" required minLength={20} maxLength={2000} rows={3} error={err("purpose")}
          hint="Why the information is needed. The reviewer and auditors read this." />
        <TextField label="Legal basis or reference" name="legalBasis" required minLength={3} maxLength={300}
          error={err("legalBasis")} hint="Case number, warrant, audit reference or the provision relied on." />
      </fieldset>
      <SubmitButton pendingLabel="Submitting…">Submit for review</SubmitButton>
    </form>
  );
}

export function DecisionForm({ id, version }: { id: string; version: number }) {
  const [state, action] = useActionState<FormState, FormData>(decideRequest.bind(null, id, version), initialFormState);
  return (
    <form action={action} className="space-y-4">
      <FormMessage state={state} />
      <fieldset className="flex flex-wrap gap-4">
        <legend className="mb-2 text-sm font-medium text-slate-700">Decision</legend>
        <label className="flex items-center gap-2 text-sm"><input type="radio" name="decision" value="APPROVE" required /> Approve</label>
        <label className="flex items-center gap-2 text-sm"><input type="radio" name="decision" value="REJECT" /> Reject</label>
      </fieldset>
      <TextAreaField label="Note (required to reject)" id="decision-note" name="note" maxLength={1000} rows={2}
        error={state.fieldErrors?.note} />
      <SubmitButton pendingLabel="Recording…">Record decision</SubmitButton>
    </form>
  );
}

export function WithdrawButton({ id, version }: { id: string; version: number }) {
  const [state, action] = useActionState<FormState>(withdrawRequest.bind(null, id, version), initialFormState);
  return (
    <form action={action} className="space-y-3">
      <FormMessage state={state} />
      <SubmitButton variant="secondary" pendingLabel="Withdrawing…">Withdraw request</SubmitButton>
    </form>
  );
}
