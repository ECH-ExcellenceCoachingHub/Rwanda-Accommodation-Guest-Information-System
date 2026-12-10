"use client";

import { useActionState } from "react";
import { TextField } from "@/components/ui/Field";
import { Alert, SyntheticDataNotice } from "@/components/ui/Feedback";
import { FormMessage, SubmitButton } from "@/components/ui/FormBits";
import { initialFormState } from "@/lib/forms";
import { lookupTin, registerBusiness, type TinLookupState } from "./actions";

/** Step 1: TIN lookup, then registration of the business with registry data or manual entry. */
export function BusinessRegistration() {
  const [lookupState, lookupAction] = useActionState<TinLookupState, FormData>(lookupTin, initialFormState);
  const [registerState, registerAction] = useActionState(registerBusiness, initialFormState);
  const lookup = lookupState.lookup;
  const found = lookup?.status === "FOUND";
  const err = (name: string) => registerState.fieldErrors?.[name];

  return (
    <div className="space-y-6">
      <form action={lookupAction} className="flex flex-col gap-3 sm:flex-row sm:items-end">
        <div className="sm:w-64">
          <TextField label="Business TIN" name="tin" inputMode="numeric" pattern="\d{9}" maxLength={9} required
            defaultValue={lookupState.tin} error={lookupState.fieldErrors?.tin} hint="9-digit Taxpayer Identification Number" />
        </div>
        <SubmitButton pendingLabel="Looking up…" variant="secondary">Look up TIN</SubmitButton>
      </form>
      {lookupState.status === "error" && !lookupState.fieldErrors && <FormMessage state={lookupState} />}

      {lookup && (
        <div className="space-y-4">
          {lookup.syntheticData && <SyntheticDataNotice source={lookup.source ?? "mock"} />}
          {lookup.alreadyRegistered ? (
            <Alert tone="warning" title="This business is already registered in RAGIS.">
              Ask an existing representative of the business, or RAGIS support, to add you as a representative.
            </Alert>
          ) : (
            <>
              {found && (
                <Alert tone="success" title="Taxpayer record found">
                  <span className="block">{lookup.taxpayer?.legalName}</span>
                  {lookup.taxpayer?.taxpayerStatus && <span className="block text-xs">Taxpayer status: {lookup.taxpayer.taxpayerStatus}</span>}
                </Alert>
              )}
              {lookup.status === "NOT_FOUND" && (
                <Alert tone="warning" title="TIN not found in the taxpayer registry">
                  You may continue by entering the legal name. The registration will be flagged for review.
                </Alert>
              )}
              {lookup.status === "UNAVAILABLE" && (
                <Alert tone="warning" title="Taxpayer registry unavailable">
                  You may continue by entering the legal name. The registration will be flagged for review.
                </Alert>
              )}
              <p className="text-xs text-slate-600">{lookup.notice}</p>

              <form action={registerAction} className="grid grid-cols-1 gap-4 rounded-lg border border-slate-200 bg-white p-5 sm:grid-cols-2">
                <FormMessage state={registerState} />
                <input type="hidden" name="tin" value={lookupState.tin} />
                {!found && (
                  <TextField label="Legal name" name="legalName" required maxLength={255} error={err("legalName")} />
                )}
                <TextField label="Trading name" name="tradingName" maxLength={255}
                  defaultValue={found ? lookup.taxpayer?.tradingName ?? "" : undefined} error={err("tradingName")} />
                <TextField label="Contact email" name="contactEmail" type="email" maxLength={254} error={err("contactEmail")} />
                <TextField label="Contact phone" name="contactPhone" type="tel" error={err("contactPhone")} />
                <div className="sm:col-span-2">
                  <TextField label="Postal address" name="postalAddress" maxLength={255} error={err("postalAddress")} />
                </div>
                <div className="sm:col-span-2">
                  <SubmitButton pendingLabel="Registering…">Register business and continue</SubmitButton>
                </div>
              </form>
            </>
          )}
        </div>
      )}
    </div>
  );
}
