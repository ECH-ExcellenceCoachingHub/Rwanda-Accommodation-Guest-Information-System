"use client";

import { useActionState } from "react";
import { SelectField, TextAreaField, TextField } from "@/components/ui/Field";
import { FormMessage, SubmitButton } from "@/components/ui/FormBits";
import { humanize } from "@/lib/format";
import { initialFormState } from "@/lib/forms";
import { assignStaff, revokeStaff, transitionFacility } from "./actions";

export function StatusChangeForm({ facilityId, targets }: { facilityId: string; targets: string[] }) {
  const [state, action] = useActionState(transitionFacility.bind(null, facilityId), initialFormState);
  return (
    <form action={action} className="space-y-3">
      <FormMessage state={state} />
      <SelectField label="New status" name="targetStatus" required defaultValue="">
        <option value="" disabled>Choose…</option>
        {targets.map((t) => <option key={t} value={t}>{humanize(t)}</option>)}
      </SelectField>
      <TextAreaField label="Reason" name="reason" required minLength={5} maxLength={1000} rows={3}
        error={state.fieldErrors?.reason} hint="Recorded permanently in the facility's status history." />
      <SubmitButton pendingLabel="Updating…">Change status</SubmitButton>
    </form>
  );
}

export function AssignStaffForm({ facilityId }: { facilityId: string }) {
  const [state, action] = useActionState(assignStaff.bind(null, facilityId), initialFormState);
  const err = (n: string) => state.fieldErrors?.[n];
  return (
    <form action={action} className="grid grid-cols-1 gap-3 sm:grid-cols-3">
      <div className="sm:col-span-3"><FormMessage state={state} /></div>
      <TextField label="User account ID" name="userSubject" required maxLength={64} error={err("userSubject")}
        hint="The account ID issued by the identity provider." />
      <TextField label="Display name" name="displayName" required maxLength={200} error={err("displayName")} />
      <SelectField label="Facility role" name="facilityRole" required defaultValue="RECEPTIONIST">
        <option value="RECEPTIONIST">Receptionist</option>
        <option value="FACILITY_MANAGER">Facility manager</option>
      </SelectField>
      <div><SubmitButton pendingLabel="Assigning…">Assign</SubmitButton></div>
    </form>
  );
}

export function RevokeStaffButton({ facilityId, assignmentId, name }: { facilityId: string; assignmentId: string; name: string }) {
  const [state, action] = useActionState(revokeStaff.bind(null, facilityId, assignmentId), initialFormState);
  return (
    <form action={action} className="inline">
      {state.status === "error" && <span role="alert" className="mr-2 text-xs text-red-700">{state.message}</span>}
      <SubmitButton variant="secondary" pendingLabel="Revoking…">
        <span>Revoke<span className="sr-only"> access for {name}</span></span>
      </SubmitButton>
    </form>
  );
}
