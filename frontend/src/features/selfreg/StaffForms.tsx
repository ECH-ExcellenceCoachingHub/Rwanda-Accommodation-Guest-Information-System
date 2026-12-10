"use client";

import { useActionState } from "react";
import { SelectField, TextAreaField, TextField } from "@/components/ui/Field";
import { FormMessage, SubmitButton } from "@/components/ui/FormBits";
import { initialFormState, type FormState } from "@/lib/forms";
import { acceptArrival, generateQr, rejectArrival, revokeQr } from "./staff-actions";

type Country = { code?: string; name?: string };
type Submitted = {
  documentType?: string; issuingCountry?: string; documentNumber?: string; givenNames?: string; surname?: string;
  dateOfBirth?: string; sex?: string; nationality?: string; phone?: string; email?: string;
};

export function GenerateQrButton({ facilityId, replacing }: { facilityId: string; replacing: boolean }) {
  const [state, action] = useActionState<FormState>(generateQr.bind(null, facilityId), initialFormState);
  return (
    <form action={action} className="space-y-3">
      <FormMessage state={state} />
      <SubmitButton variant={replacing ? "secondary" : "primary"} pendingLabel="Creating…">
        {replacing ? "Replace with a new QR code" : "Create QR code"}
      </SubmitButton>
    </form>
  );
}

export function RevokeQrForm({ facilityId }: { facilityId: string }) {
  const [state, action] = useActionState<FormState, FormData>(revokeQr.bind(null, facilityId), initialFormState);
  return (
    <form action={action} className="space-y-3">
      <FormMessage state={state} />
      <TextField label="Reason for revoking" id="revoke-reason" name="reason" required minLength={5} maxLength={300}
        error={state.fieldErrors?.reason} />
      <SubmitButton variant="danger" pendingLabel="Revoking…">Revoke QR code</SubmitButton>
    </form>
  );
}

const DOCUMENTS = [
  { value: "NATIONAL_ID", label: "National ID card" },
  { value: "PASSPORT", label: "Passport" },
  { value: "RESIDENCE_PERMIT", label: "Residence permit" },
  { value: "REFUGEE_ID", label: "Refugee ID" },
];
const SEXES = [
  { value: "FEMALE", label: "Female" },
  { value: "MALE", label: "Male" },
  { value: "UNSPECIFIED", label: "Unspecified (X)" },
];

/** The guest's details, editable: reception corrects them against the physical document first. */
export function AcceptArrivalForm({ facilityId, id, version, submitted, countries, today }: {
  facilityId: string; id: string; version: number; submitted: Submitted; countries: Country[]; today: string;
}) {
  const [state, action] = useActionState<FormState, FormData>(acceptArrival.bind(null, facilityId, id, version), initialFormState);
  const err = (n: string) => state.fieldErrors?.[n];
  const country = (name: string, label: string) => (
    <SelectField label={label} name={name} required defaultValue={submitted[name as keyof Submitted] ?? ""} error={err(name)}>
      <option value="" disabled>Choose…</option>
      {countries.map((c) => <option key={c.code} value={c.code}>{c.name}</option>)}
    </SelectField>
  );
  return (
    <form action={action} className="space-y-6" autoComplete="off">
      <FormMessage state={state} />
      <fieldset className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <legend className="mb-2 text-sm font-semibold text-navy-900">Identity document</legend>
        <SelectField label="Document type" name="documentType" required defaultValue={submitted.documentType} error={err("documentType")}>
          {DOCUMENTS.map((d) => <option key={d.value} value={d.value}>{d.label}</option>)}
        </SelectField>
        {country("issuingCountry", "Issuing country")}
        <TextField label="Document number" name="documentNumber" required maxLength={40} spellCheck={false}
          defaultValue={submitted.documentNumber} error={err("documentNumber")} />
      </fieldset>
      <fieldset className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <legend className="mb-2 text-sm font-semibold text-navy-900">Guest, as printed on the document</legend>
        <TextField label="Surname" name="surname" required maxLength={150} defaultValue={submitted.surname} error={err("surname")} />
        <TextField label="Given names" name="givenNames" maxLength={150} defaultValue={submitted.givenNames} error={err("givenNames")} />
        <TextField label="Date of birth" name="dateOfBirth" type="date" required max={today} defaultValue={submitted.dateOfBirth} error={err("dateOfBirth")} />
        <SelectField label="Sex (as on the document)" name="sex" required defaultValue={submitted.sex ?? ""} error={err("sex")}>
          <option value="" disabled>Choose…</option>
          {SEXES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
        </SelectField>
        {country("nationality", "Nationality")}
      </fieldset>
      <fieldset className="grid grid-cols-1 gap-4 sm:grid-cols-2">
        <legend className="mb-2 text-sm font-semibold text-navy-900">Contact</legend>
        <TextField label="Phone (optional)" name="phone" type="tel" maxLength={24} defaultValue={submitted.phone} error={err("phone")} />
        <TextField label="Email (optional)" name="email" type="email" maxLength={254} defaultValue={submitted.email} error={err("email")} />
      </fieldset>
      <SubmitButton pendingLabel="Registering and verifying…">I checked the document: register guest</SubmitButton>
    </form>
  );
}

export function RejectArrivalForm({ facilityId, id, version }: { facilityId: string; id: string; version: number }) {
  const [state, action] = useActionState<FormState, FormData>(rejectArrival.bind(null, facilityId, id, version), initialFormState);
  return (
    <form action={action} className="space-y-3">
      <FormMessage state={state} />
      <TextAreaField label="Reason" id="reject-reason" name="reason" required minLength={5} maxLength={300} rows={2}
        error={state.fieldErrors?.reason} hint="The guest's details are deleted; the reason is kept." />
      <SubmitButton variant="danger" pendingLabel="Rejecting…">Reject</SubmitButton>
    </form>
  );
}
