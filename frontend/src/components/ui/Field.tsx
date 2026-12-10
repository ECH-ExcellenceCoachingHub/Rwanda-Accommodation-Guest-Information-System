import type { InputHTMLAttributes, ReactNode, SelectHTMLAttributes, TextareaHTMLAttributes } from "react";
import { cn } from "@/lib/cn";

const control =
  "block w-full rounded-lg border bg-white px-3 py-2.5 text-sm text-ink-900 shadow-xs " +
  "placeholder:text-slate-400 focus:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-100 " +
  "disabled:bg-slate-100";

type FieldProps = { label: string; name: string; id?: string; error?: string; hint?: string; children?: ReactNode };

/** Label + control + hint + error, wired with aria attributes. */
function FieldFrame({ label, id: name, error, hint, children }: { label: string; id: string; error?: string; hint?: string; children?: ReactNode }) {
  return (
    <div className="space-y-1">
      <label htmlFor={name} className="block text-sm font-medium text-ink-700">
        {label}
      </label>
      {children}
      {hint && !error && (
        <p id={`${name}-hint`} className="text-xs text-slate-500">
          {hint}
        </p>
      )}
      {error && (
        <p id={`${name}-error`} className="text-xs font-medium text-red-700">
          {error}
        </p>
      )}
    </div>
  );
}

function describedBy(name: string, error?: string, hint?: string) {
  return error ? `${name}-error` : hint ? `${name}-hint` : undefined;
}

export function TextField({
  label,
  name,
  id,
  error,
  hint,
  className,
  ...props
}: Omit<FieldProps, "children"> & InputHTMLAttributes<HTMLInputElement>) {
  const fid = id ?? name;
  return (
    <FieldFrame label={label} id={fid} error={error} hint={hint}>
      <input
        id={fid}
        name={name}
        aria-invalid={error ? true : undefined}
        aria-describedby={describedBy(fid, error, hint)}
        className={cn(control, error ? "border-red-600" : "border-slate-300", className)}
        {...props}
      />
    </FieldFrame>
  );
}

export function SelectField({
  label,
  name,
  id,
  error,
  hint,
  children,
  className,
  ...props
}: FieldProps & SelectHTMLAttributes<HTMLSelectElement>) {
  const fid = id ?? name;
  return (
    <FieldFrame label={label} id={fid} error={error} hint={hint}>
      <select
        id={fid}
        name={name}
        aria-invalid={error ? true : undefined}
        aria-describedby={describedBy(fid, error, hint)}
        className={cn(control, error ? "border-red-600" : "border-slate-300", className)}
        {...props}
      >
        {children}
      </select>
    </FieldFrame>
  );
}

export function TextAreaField({
  label,
  name,
  id,
  error,
  hint,
  className,
  ...props
}: Omit<FieldProps, "children"> & TextareaHTMLAttributes<HTMLTextAreaElement>) {
  const fid = id ?? name;
  return (
    <FieldFrame label={label} id={fid} error={error} hint={hint}>
      <textarea
        id={fid}
        name={name}
        aria-invalid={error ? true : undefined}
        aria-describedby={describedBy(fid, error, hint)}
        className={cn(control, error ? "border-red-600" : "border-slate-300", className)}
        {...props}
      />
    </FieldFrame>
  );
}
