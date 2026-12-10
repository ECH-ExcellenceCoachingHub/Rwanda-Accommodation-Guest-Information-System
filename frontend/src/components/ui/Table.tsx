import type { ReactNode } from "react";
import Link from "next/link";
import { cn } from "@/lib/cn";

export function Table({ caption, head, children }: { caption: string; head: string[]; children: ReactNode }) {
  return (
    <div className="overflow-x-auto rounded-xl border border-slate-200 bg-white shadow-sm">
      <table className="min-w-full divide-y divide-slate-200 text-sm">
        <caption className="sr-only">{caption}</caption>
        <thead className="bg-slate-50/80">
          <tr>
            {head.map((h) => (
              <th key={h} scope="col" className="px-4 py-3 text-left text-[11px] font-semibold uppercase tracking-wider text-ink-500">
                {h}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100">{children}</tbody>
      </table>
    </div>
  );
}

export function Td({ children, className }: { children: ReactNode; className?: string }) {
  return <td className={cn("px-4 py-3 align-top text-ink-700", className)}>{children}</td>;
}

/** Page navigation that preserves the current filters. */
export function Pagination({ page, totalPages, totalItems, hrefFor }: {
  page: number;
  totalPages: number;
  totalItems: number;
  hrefFor: (page: number) => string;
}) {
  if (totalPages <= 1) return <p className="mt-3 text-xs text-slate-500">{totalItems} result{totalItems === 1 ? "" : "s"}</p>;
  return (
    <nav aria-label="Pagination" className="mt-3 flex items-center justify-between text-sm">
      <p className="text-xs text-slate-500">
        Page {page + 1} of {totalPages} · {totalItems} results
      </p>
      <div className="flex gap-2">
        {page > 0 && <Link className="rounded-md border border-slate-300 bg-white px-3 py-1.5 hover:bg-slate-50" href={hrefFor(page - 1)}>Previous</Link>}
        {page + 1 < totalPages && <Link className="rounded-md border border-slate-300 bg-white px-3 py-1.5 hover:bg-slate-50" href={hrefFor(page + 1)}>Next</Link>}
      </div>
    </nav>
  );
}
