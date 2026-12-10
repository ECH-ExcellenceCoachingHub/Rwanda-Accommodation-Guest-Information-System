"use client";

import { useActionState, useState } from "react";
import { SelectField, TextField } from "@/components/ui/Field";
import { FormMessage, SubmitButton } from "@/components/ui/FormBits";
import { Button } from "@/components/ui/Button";
import { initialFormState, type FormState } from "@/lib/forms";
import { startRegistration, submitRegistration } from "./actions";

type Country = { code?: string; name?: string };

const DOCUMENTS = [
  { value: "NATIONAL_ID", label: "National ID card", hint: "Rwandan ID: 16 digits" },
  { value: "PASSPORT", label: "Passport", hint: "As printed on the photo page" },
  { value: "RESIDENCE_PERMIT", label: "Residence permit", hint: "As printed on the permit" },
  { value: "REFUGEE_ID", label: "Refugee ID", hint: "As printed on the card" },
];
const SEXES = [
  { value: "FEMALE", label: "Female" },
  { value: "MALE", label: "Male" },
  { value: "UNSPECIFIED", label: "Unspecified (X)" },
];

export function StartForm({ token, noticeVersion }: { token: string; noticeVersion: string }) {
  const [state, action] = useActionState<FormState, FormData>(startRegistration.bind(null, token), initialFormState);
  return (
    <form action={action} className="space-y-4">
      <FormMessage state={state} />
      <label className="flex items-start gap-3 rounded-md border border-slate-300 bg-white p-3 text-sm">
        <input type="checkbox" name="notice" value={noticeVersion} required className="mt-0.5 h-5 w-5 shrink-0" />
        <span>I have read the privacy notice and want to enter my details online.</span>
      </label>
      {state.fieldErrors?.notice && <p className="text-xs font-medium text-red-700">{state.fieldErrors.notice}</p>}
      <SubmitButton pendingLabel="Starting…">Start registration</SubmitButton>
    </form>
  );
}

type Values = Record<string, string>;

const FIELDS: { name: string; label: string }[] = [
  { name: "documentType", label: "Document" },
  { name: "issuingCountry", label: "Issued by" },
  { name: "documentNumber", label: "Document number" },
  { name: "surname", label: "Surname" },
  { name: "givenNames", label: "Given names" },
  { name: "dateOfBirth", label: "Date of birth" },
  { name: "sex", label: "Sex" },
  { name: "nationality", label: "Nationality" },
  { name: "phone", label: "Phone" },
  { name: "email", label: "Email" },
];

/** Details, then a review step; nothing is sent until the guest confirms the summary. */
export function DetailsForm({ token, countries, today }: { token: string; countries: Country[]; today: string }) {
  const [state, action] = useActionState<FormState, FormData>(submitRegistration.bind(null, token), initialFormState);
  const [values, setValues] = useState<Values>({ documentType: "PASSPORT", issuingCountry: "", nationality: "" });
  const [reviewing, setReviewing] = useState(false);
  const err = (n: string) => (reviewing ? undefined : state.fieldErrors?.[n]);
  const set = (name: string) => (e: { target: { value: string } }) => setValues((v) => ({ ...v, [name]: e.target.value }));
  const countryName = (code?: string) => countries.find((c) => c.code === code)?.name ?? code ?? "";
  const shown = (name: string): string => {
    const v = values[name] ?? "";
    if (!v) return "—";
    if (name === "documentType") return DOCUMENTS.find((d) => d.value === v)?.label ?? v;
    if (name === "sex") return SEXES.find((s) => s.value === v)?.label ?? v;
    if (name === "issuingCountry" || name === "nationality") return countryName(v);
    return v;
  };
  const doc = DOCUMENTS.find((d) => d.value === values.documentType);
  const hasErrors = state.status === "error";

  if (reviewing) {
    return (
      <form action={action} className="space-y-5">
        <FormMessage state={state} />
        <h2 className="text-base font-semibold text-navy-900">Check your details</h2>
        <dl className="divide-y divide-slate-200 rounded-md border border-slate-200 bg-white">
          {FIELDS.map((f) => (
            <div key={f.name} className="flex justify-between gap-4 px-4 py-2.5 text-sm">
              <dt className="text-slate-600">{f.label}</dt>
              <dd className="text-right font-medium text-slate-900 [overflow-wrap:anywhere]">{shown(f.name)}</dd>
            </div>
          ))}
        </dl>
        {FIELDS.map((f) => <input key={f.name} type="hidden" name={f.name} value={values[f.name] ?? ""} />)}
        <div className="flex flex-wrap gap-3">
          <SubmitButton pendingLabel="Sending…">Send to reception</SubmitButton>
          <Button type="button" variant="secondary" onClick={() => setReviewing(false)}>Edit details</Button>
        </div>
        {hasErrors && state.fieldErrors && (
          <p className="text-sm text-red-700">Some details need attention. Choose “Edit details” to fix them.</p>
        )}
      </form>
    );
  }

  return (
    <form className="space-y-6" autoComplete="off" onSubmit={(e) => { e.preventDefault(); setReviewing(true); }}>
      <FormMessage state={state} />
      <fieldset className="space-y-4">
        <legend className="mb-1 text-sm font-semibold text-navy-900">Your identity document</legend>
        <SelectField label="Document type" name="documentType" required value={values.documentType} onChange={set("documentType")} error={err("documentType")}>
          {DOCUMENTS.map((d) => <option key={d.value} value={d.value}>{d.label}</option>)}
        </SelectField>
        <SelectField label="Issuing country" name="issuingCountry" required value={values.issuingCountry} onChange={set("issuingCountry")} error={err("issuingCountry")}>
          <option value="" disabled>Choose…</option>
          {countries.map((c) => <option key={c.code} value={c.code}>{c.name}</option>)}
        </SelectField>
        <TextField label="Document number" name="documentNumber" required maxLength={40} spellCheck={false} autoCapitalize="characters"
          value={values.documentNumber ?? ""} onChange={set("documentNumber")} hint={doc?.hint} error={err("documentNumber")} />
      </fieldset>
      <fieldset className="space-y-4">
        <legend className="mb-1 text-sm font-semibold text-navy-900">You, exactly as on the document</legend>
        <TextField label="Surname" name="surname" required maxLength={150} value={values.surname ?? ""} onChange={set("surname")} error={err("surname")} />
        <TextField label="Given names" name="givenNames" maxLength={150} value={values.givenNames ?? ""} onChange={set("givenNames")} error={err("givenNames")} />
        <TextField label="Date of birth" name="dateOfBirth" type="date" required max={today} value={values.dateOfBirth ?? ""} onChange={set("dateOfBirth")} error={err("dateOfBirth")} />
        <SelectField label="Sex (as on the document)" name="sex" required value={values.sex ?? ""} onChange={set("sex")} error={err("sex")}>
          <option value="" disabled>Choose…</option>
          {SEXES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
        </SelectField>
        <SelectField label="Nationality" name="nationality" required value={values.nationality} onChange={set("nationality")} error={err("nationality")}>
          <option value="" disabled>Choose…</option>
          {countries.map((c) => <option key={c.code} value={c.code}>{c.name}</option>)}
        </SelectField>
      </fieldset>
      <fieldset className="space-y-4">
        <legend className="mb-1 text-sm font-semibold text-navy-900">Contact (optional)</legend>
        <TextField label="Phone" name="phone" type="tel" maxLength={24} value={values.phone ?? ""} onChange={set("phone")}
          hint="International format, e.g. +250 788 000 000" error={err("phone")} />
        <TextField label="Email" name="email" type="email" maxLength={254} value={values.email ?? ""} onChange={set("email")} error={err("email")} />
      </fieldset>
      <Button type="submit">Review details</Button>
    </form>
  );
}
