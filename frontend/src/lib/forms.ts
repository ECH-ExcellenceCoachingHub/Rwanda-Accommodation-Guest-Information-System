/** Result of a server action submitted from a form (serialisable, safe to send to the browser). */
export type FormState = {
  status: "idle" | "success" | "error";
  message?: string;
  fieldErrors?: Record<string, string>;
  correlationId?: string;
};

export const initialFormState: FormState = { status: "idle" };

export function text(form: FormData, name: string): string {
  const value = form.get(name);
  return typeof value === "string" ? value.trim() : "";
}

export function optionalText(form: FormData, name: string): string | undefined {
  const value = text(form, name);
  return value === "" ? undefined : value;
}

export function optionalNumber(form: FormData, name: string): number | undefined {
  const value = text(form, name);
  if (value === "") return undefined;
  const n = Number(value);
  return Number.isFinite(n) ? n : NaN;
}

type ProblemLike = { status?: number; code?: string; detail?: string; correlationId?: string; errors?: { field: string; message: string }[] };

/**
 * Maps an API problem to form state. Nested field paths ("profile.name") map to the last segment so
 * they land on the matching input.
 */
export function problemToFormState(problem: ProblemLike): FormState {
  const fieldErrors: Record<string, string> = {};
  for (const e of problem.errors ?? []) {
    const field = e.field.split(".").pop() ?? e.field;
    fieldErrors[field] ??= e.message;
  }
  return {
    status: "error",
    message: problem.detail ?? "The request could not be completed.",
    fieldErrors: Object.keys(fieldErrors).length ? fieldErrors : undefined,
    correlationId: problem.correlationId,
  };
}
