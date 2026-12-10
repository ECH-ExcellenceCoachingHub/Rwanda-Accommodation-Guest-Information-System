"use client";

import { useFormStatus } from "react-dom";
import type { ReactNode } from "react";
import type { FormState } from "@/lib/forms";
import { Button } from "./Button";
import { Alert } from "./Feedback";

/** Submit button that disables itself and announces progress while the action runs. */
export function SubmitButton({ children, pendingLabel = "Saving…", variant }: {
  children: ReactNode;
  pendingLabel?: string;
  variant?: "primary" | "secondary" | "danger";
}) {
  const { pending } = useFormStatus();
  return (
    <Button type="submit" variant={variant} disabled={pending} aria-disabled={pending}>
      {pending ? pendingLabel : children}
    </Button>
  );
}

export function FormMessage({ state }: { state: FormState }) {
  if (state.status === "idle" || !state.message) return null;
  return (
    <Alert tone={state.status === "success" ? "success" : "error"}>
      {state.message}
      {state.correlationId && <span className="mt-1 block text-xs opacity-80">Reference: {state.correlationId}</span>}
    </Alert>
  );
}
