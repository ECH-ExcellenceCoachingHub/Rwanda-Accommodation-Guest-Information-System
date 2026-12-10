import { humanize } from "@/lib/format";
import { cn } from "@/lib/cn";

const tones: Record<string, string> = {
  ACTIVE: "bg-brand-50 text-brand-800 ring-brand-200",
  VERIFIED: "bg-brand-50 text-brand-800 ring-brand-200",
  PENDING_VERIFICATION: "bg-amber-50 text-amber-800 ring-amber-200",
  SUSPENDED: "bg-orange-50 text-orange-800 ring-orange-200",
  REJECTED: "bg-red-50 text-red-800 ring-red-200",
  CLOSED: "bg-slate-100 text-slate-700 ring-slate-300",
  UNVERIFIED: "bg-slate-100 text-slate-700 ring-slate-300",
  MISMATCH: "bg-red-50 text-red-800 ring-red-200",
  NOT_FOUND: "bg-red-50 text-red-800 ring-red-200",
  IN_HOUSE: "bg-brand-50 text-brand-800 ring-brand-200",
  CHECKED_OUT: "bg-slate-100 text-slate-700 ring-slate-300",
  VOIDED: "bg-red-50 text-red-800 ring-red-200",
  AVAILABLE: "bg-brand-50 text-brand-800 ring-brand-200",
  OUT_OF_SERVICE: "bg-amber-50 text-amber-800 ring-amber-200",
  RETIRED: "bg-slate-100 text-slate-700 ring-slate-300",
  SUBMITTED: "bg-brand-50 text-brand-800 ring-brand-200",
  LATE: "bg-amber-50 text-amber-800 ring-amber-200",
  AMENDED: "bg-sky-50 text-sky-800 ring-sky-200",
  MISSING: "bg-red-50 text-red-800 ring-red-200",
  DUE: "bg-amber-50 text-amber-800 ring-amber-200",
  OPEN: "bg-slate-100 text-slate-700 ring-slate-300",
  PENDING: "bg-amber-50 text-amber-800 ring-amber-200",
  ACCEPTED: "bg-brand-50 text-brand-800 ring-brand-200",
  EXPIRED: "bg-slate-100 text-slate-700 ring-slate-300",
  REVOKED: "bg-slate-100 text-slate-700 ring-slate-300",
};

/** Status pill; the text always carries the meaning (colour is never the only signal). */
export function StatusBadge({ status }: { status: string | null | undefined }) {
  return (
    <span className={cn("inline-flex items-center rounded-full px-2 py-0.5 text-xs font-medium ring-1 ring-inset",
      (status && tones[status]) || "bg-slate-100 text-slate-700 ring-slate-300")}>
      {humanize(status)}
    </span>
  );
}
