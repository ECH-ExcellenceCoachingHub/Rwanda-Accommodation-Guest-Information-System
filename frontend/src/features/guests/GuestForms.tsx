"use client";

import { useActionState } from "react";
import { SelectField, TextField } from "@/components/ui/Field";
import { FormMessage, SubmitButton } from "@/components/ui/FormBits";
import { initialFormState } from "@/lib/forms";
import { correctIdentity, registerGuest, reverifyGuest, updateGuestContact, type GuestFormState } from "./actions";

type Country = { code?: string; name?: string };
type Option = { value: string; label: string };

const SEXES: Option[] = [
  { value: "FEMALE", label: "Female" },
  { value: "MALE", label: "Male" },
  { value: "UNSPECIFIED", label: "Unspecified (X)" },
];

function todayInKigali(): string {
  return new Intl.DateTimeFormat("en-CA", { timeZone: "Africa/Kigali" }).format(new Date());
}

function CountrySelect({ label, name, countries, defaultValue, error, hint }: {
  label: string; name: string; countries: Country[]; defaultValue?: string; error?: string; hint?: string;
}) {
  return (
    <SelectField label={label} name={name} required defaultValue={defaultValue ?? "RWA"} error={error} hint={hint}>
      {countries.map((c) => <option key={c.code} value={c.code}>{c.name}</option>)}
    </SelectField>
  );
}

function PersonFields({ err, countries, defaults }: {
  err: (n: string) => string | undefined;
  countries: Country[];
  defaults?: { surname?: string; givenNames?: string; dateOfBirth?: string; sex?: string; nationality?: string };
}) {
  return (
    <>
      <TextField label="Surname" name="surname" required maxLength={150} autoComplete="off"
        defaultValue={defaults?.surname} error={err("surname")} />
      <TextField label="Given names" name="givenNames" maxLength={150} autoComplete="off"
        defaultValue={defaults?.givenNames} error={err("givenNames")} />
      <TextField label="Date of birth" name="dateOfBirth" type="date" required max={todayInKigali()}
        defaultValue={defaults?.dateOfBirth} error={err("dateOfBirth")} />
      <SelectField label="Sex (as on the document)" name="sex" required defaultValue={defaults?.sex ?? ""} error={err("sex")}>
        <option value="" disabled>Choose…</option>
        {SEXES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
      </SelectField>
      <CountrySelect label="Nationality" name="nationality" countries={countries}
        defaultValue={defaults?.nationality} error={err("nationality")} />
    </>
  );
}

function ContactFields({ err, defaults }: { err: (n: string) => string | undefined; defaults?: { phone?: string; email?: string } }) {
  return (
    <>
      <TextField label="Phone (optional)" name="phone" type="tel" maxLength={24} autoComplete="off"
        defaultValue={defaults?.phone} error={err("phone")} hint="International format, e.g. +250 788 000 000" />
      <TextField label="Email (optional)" name="email" type="email" maxLength={254} autoComplete="off"
        defaultValue={defaults?.email} error={err("email")} />
    </>
  );
}

/** Registration from the identity document presented at reception. */
export function RegisterGuestForm({ facilityId, countries, documentTypes }: {
  facilityId: string; countries: Country[]; documentTypes: Option[];
}) {
  const [state, action] = useActionState<GuestFormState, FormData>(registerGuest.bind(null, facilityId), initialFormState);
  const err = (n: string) => state.fieldErrors?.[n];
  return (
    <form action={action} className="space-y-6" autoComplete="off">
      <FormMessage state={state} />
      <fieldset className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <legend className="mb-2 text-sm font-semibold text-navy-900">Identity document</legend>
        <SelectField label="Document type" name="documentType" required defaultValue="NATIONAL_ID" error={err("documentType")}>
          {documentTypes.map((d) => <option key={d.value} value={d.value}>{d.label}</option>)}
        </SelectField>
        <CountrySelect label="Issuing country" name="issuingCountry" countries={countries} error={err("issuingCountry")} />
        <TextField label="Document number" name="documentNumber" required maxLength={40} autoComplete="off"
          spellCheck={false} error={err("documentNumber")} hint="Spaces and dashes are ignored." />
      </fieldset>
      <fieldset className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <legend className="mb-2 text-sm font-semibold text-navy-900">Guest, exactly as printed on the document</legend>
        <PersonFields err={err} countries={countries} />
      </fieldset>
      <fieldset className="grid grid-cols-1 gap-4 sm:grid-cols-2">
        <legend className="mb-2 text-sm font-semibold text-navy-900">Contact</legend>
        <ContactFields err={err} />
      </fieldset>
      <SubmitButton pendingLabel="Registering and verifying…">Register guest</SubmitButton>
    </form>
  );
}

export function ReverifyButton({ facilityId, guestId }: { facilityId: string; guestId: string }) {
  const [state, action] = useActionState<GuestFormState>(reverifyGuest.bind(null, facilityId, guestId), initialFormState);
  return (
    <form action={action} className="space-y-3">
      <FormMessage state={state} />
      <SubmitButton variant="secondary" pendingLabel="Verifying…">Verify again</SubmitButton>
    </form>
  );
}

export function CorrectIdentityForm({ facilityId, guestId, version, countries, defaults }: {
  facilityId: string; guestId: string; version: number; countries: Country[];
  defaults: { surname?: string; givenNames?: string; dateOfBirth?: string; sex?: string; nationality?: string };
}) {
  const [state, action] = useActionState<GuestFormState, FormData>(
    correctIdentity.bind(null, facilityId, guestId, version), initialFormState);
  const err = (n: string) => state.fieldErrors?.[n];
  return (
    <form action={action} className="space-y-4">
      <FormMessage state={state} />
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <PersonFields err={err} countries={countries} defaults={defaults} />
      </div>
      <SubmitButton pendingLabel="Saving and verifying…">Save correction</SubmitButton>
    </form>
  );
}

export function ContactForm({ facilityId, guestId, version, defaults }: {
  facilityId: string; guestId: string; version: number; defaults: { phone?: string; email?: string };
}) {
  const [state, action] = useActionState<GuestFormState, FormData>(
    updateGuestContact.bind(null, facilityId, guestId, version), initialFormState);
  const err = (n: string) => state.fieldErrors?.[n];
  return (
    <form action={action} className="space-y-4">
      <FormMessage state={state} />
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
        <ContactFields err={err} defaults={defaults} />
      </div>
      <SubmitButton>Save contact details</SubmitButton>
    </form>
  );
}
