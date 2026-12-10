"use client";

import { useActionState } from "react";
import { SelectField, TextField } from "@/components/ui/Field";
import { FormMessage, SubmitButton } from "@/components/ui/FormBits";
import { initialFormState, type FormState } from "@/lib/forms";
import type { CategoryView, DistrictView, FacilityView } from "./data";

type Props = {
  action: (prev: FormState, form: FormData) => Promise<FormState>;
  districts: DistrictView[];
  categories: CategoryView[];
  facility?: FacilityView;
  submitLabel: string;
};

/** Facility profile form used for registration and editing. */
export function FacilityProfileForm({ action, districts, categories, facility, submitLabel }: Props) {
  const [state, formAction] = useActionState(action, initialFormState);
  const err = (name: string) => state.fieldErrors?.[name];
  return (
    <form action={formAction} className="space-y-6" noValidate={false}>
      <FormMessage state={state} />
      <fieldset className="grid grid-cols-1 gap-4 sm:grid-cols-2">
        <legend className="mb-2 text-sm font-semibold text-navy-900">Facility</legend>
        <TextField label="Facility name" name="name" required maxLength={200} defaultValue={facility?.name} error={err("name")} />
        <SelectField label="Category" name="categoryCode" required defaultValue={facility?.categoryCode ?? ""} error={err("categoryCode")}>
          <option value="" disabled>Select a category</option>
          {categories.map((c) => <option key={c.code} value={c.code}>{c.name}</option>)}
        </SelectField>
        <TextField label="Number of rooms" name="declaredRoomCount" type="number" min={1} max={10000} required
          defaultValue={facility?.declaredRoomCount} error={err("declaredRoomCount")} />
        <TextField label="Bed capacity" name="declaredBedCapacity" type="number" min={1} max={50000} required
          defaultValue={facility?.declaredBedCapacity} error={err("declaredBedCapacity")} hint="Must be at least the number of rooms." />
      </fieldset>
      <fieldset className="grid grid-cols-1 gap-4 sm:grid-cols-2">
        <legend className="mb-2 text-sm font-semibold text-navy-900">Location</legend>
        <SelectField label="District" name="districtCode" required defaultValue={facility?.address?.districtCode ?? ""} error={err("districtCode")}>
          <option value="" disabled>Select a district</option>
          {districts.map((d) => <option key={d.code} value={d.code}>{d.name} ({d.provinceName})</option>)}
        </SelectField>
        <TextField label="Sector" name="sector" required maxLength={64} defaultValue={facility?.address?.sector} error={err("sector")} />
        <TextField label="Cell" name="cell" maxLength={64} defaultValue={facility?.address?.cell} error={err("cell")} />
        <TextField label="Street address" name="streetAddress" maxLength={255} defaultValue={facility?.address?.streetAddress} error={err("streetAddress")} />
        <TextField label="Latitude" name="latitude" type="number" step="0.000001" min={-90} max={90}
          defaultValue={facility?.location?.latitude} error={err("latitude")} hint="Optional. Decimal degrees, e.g. -1.944100" />
        <TextField label="Longitude" name="longitude" type="number" step="0.000001" min={-180} max={180}
          defaultValue={facility?.location?.longitude} error={err("longitude")} hint="Optional. Decimal degrees, e.g. 30.061900" />
      </fieldset>
      <fieldset className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <legend className="mb-2 text-sm font-semibold text-navy-900">Manager on site</legend>
        <TextField label="Full name" name="managerName" required maxLength={200} defaultValue={facility?.manager?.name} error={err("managerName")} />
        <TextField label="Phone" name="managerPhone" type="tel" required defaultValue={facility?.manager?.phone} error={err("managerPhone")} hint="e.g. +250788000000" />
        <TextField label="Email" name="managerEmail" type="email" maxLength={254} defaultValue={facility?.manager?.email} error={err("managerEmail")} />
      </fieldset>
      <SubmitButton>{submitLabel}</SubmitButton>
    </form>
  );
}
