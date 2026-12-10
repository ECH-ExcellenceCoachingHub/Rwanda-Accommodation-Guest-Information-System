"use client";

import { useActionState } from "react";
import { SelectField, TextAreaField, TextField } from "@/components/ui/Field";
import { FormMessage, SubmitButton } from "@/components/ui/FormBits";
import { initialFormState } from "@/lib/forms";
import { decideLicense, submitLicense } from "./actions";

export function SubmitLicenseForm({ facilityId }: { facilityId: string }) {
  const [state, action] = useActionState(submitLicense.bind(null, facilityId), initialFormState);
  const err = (n: string) => state.fieldErrors?.[n];
  return (
    <form action={action} className="grid grid-cols-1 gap-3 sm:grid-cols-2">
      <div className="sm:col-span-2"><FormMessage state={state} /></div>
      <TextField label="Licence type" name="licenseType" required maxLength={64} defaultValue="OPERATING_LICENSE" error={err("licenseType")} />
      <TextField label="Licence number" name="licenseNumber" required maxLength={64} error={err("licenseNumber")} />
      <TextField label="Issuing authority" name="issuingAuthority" required maxLength={128} error={err("issuingAuthority")} />
      <TextField label="Issued on" name="issuedOn" type="date" required error={err("issuedOn")} />
      <TextField label="Expires on" name="expiresOn" type="date" error={err("expiresOn")} hint="Leave empty if the licence does not expire." />
      <div className="flex items-end"><SubmitButton pendingLabel="Submitting…">Submit licence</SubmitButton></div>
    </form>
  );
}

export function LicenseDecisionForm({ facilityId, licenseId }: { facilityId: string; licenseId: string }) {
  const [state, action] = useActionState(decideLicense.bind(null, facilityId, licenseId), initialFormState);
  return (
    <form action={action} className="mt-3 space-y-3 rounded-md border border-slate-200 bg-slate-50 p-3">
      <FormMessage state={state} />
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
        <SelectField label="Decision" name="decision" id={`decision-${licenseId}`} required defaultValue="">
          <option value="" disabled>Choose…</option>
          <option value="VERIFIED">Verified</option>
          <option value="REJECTED">Rejected</option>
        </SelectField>
        <div className="sm:col-span-2">
          <TextAreaField label="Note" name="note" id={`note-${licenseId}`} rows={2} maxLength={1000} hint="Record what was checked." />
        </div>
      </div>
      <SubmitButton pendingLabel="Recording…">Record decision</SubmitButton>
    </form>
  );
}
