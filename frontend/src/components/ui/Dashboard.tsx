import Link from "next/link";
import type { ReactNode } from "react";
import { cn } from "@/lib/cn";

/** Building blocks shared by the portal dashboards: a figure strip, a list of things to act on, titled sections. */

export type FigureItem = { label: string; value: ReactNode; detail?: string; warn?: boolean; href?: string };

/** Key figures in one bordered panel, separated by hairlines. */
export function FigureStrip({ label, items }: { label: string; items: FigureItem[] }) {
  return (
    <section aria-label={label}
      className={cn("grid grid-cols-2 gap-px overflow-hidden rounded-xl border border-slate-200 bg-slate-200",
        items.length >= 4 ? "lg:grid-cols-4" : items.length === 3 ? "lg:grid-cols-3" : undefined)}>
      {items.map((f) => {
        const body = (
          <>
            <p className="text-sm text-ink-500">{f.label}</p>
            <p className={cn("mt-1 text-2xl font-semibold tabular-nums text-ink-900", f.warn && "text-amber-700")}>{f.value}</p>
            {f.detail && <p className="mt-0.5 text-xs text-ink-500">{f.detail}</p>}
          </>
        );
        return f.href ? (
          <Link key={f.label} href={f.href} className="block bg-white px-5 py-4 hover:bg-slate-50">{body}</Link>
        ) : (
          <div key={f.label} className="bg-white px-5 py-4">{body}</div>
        );
      })}
    </section>
  );
}

/** A titled block with an optional link on the right of the heading. */
export function DashboardSection({ title, link, children }: {
  title: string; link?: { href: string; label: string }; children: ReactNode;
}) {
  const id = `section-${title.toLowerCase().replace(/[^a-z0-9]+/g, "-")}`;
  return (
    <section aria-labelledby={id}>
      <div className="mb-3 flex items-baseline justify-between gap-4">
        <h2 id={id} className="text-base font-semibold text-ink-900">{title}</h2>
        {link && <Link href={link.href} className="text-sm font-medium text-brand-700 hover:underline">{link.label}</Link>}
      </div>
      {children}
    </section>
  );
}

export type Task = { key: string; text: ReactNode; href: string; action: string };

/** Concrete things to act on, each with a link to where it is done. */
export function TaskList({ tasks, empty }: { tasks: Task[]; empty: string }) {
  if (tasks.length === 0) {
    return <p className="rounded-xl border border-slate-200 bg-white px-5 py-4 text-sm text-ink-500">{empty}</p>;
  }
  return (
    <ul className="divide-y divide-slate-200 rounded-xl border border-slate-200 bg-white">
      {tasks.map((t) => (
        <li key={t.key} className="flex flex-col gap-1 px-5 py-3 sm:flex-row sm:items-center sm:justify-between sm:gap-4">
          <span className="text-sm text-ink-700">{t.text}</span>
          <Link href={t.href} className="shrink-0 text-sm font-medium text-brand-700 hover:underline">{t.action}</Link>
        </li>
      ))}
    </ul>
  );
}

/** Plain table shell for dashboard lists: light header, hairline rows, scrolls sideways on phones. */
export function DashboardTable({ caption, head, minWidth = 560, children }: {
  caption: string; head: { label: string; align?: "right"; hidden?: boolean }[]; minWidth?: number; children: ReactNode;
}) {
  return (
    <div className="overflow-x-auto rounded-xl border border-slate-200 bg-white">
      <table className="w-full text-sm" style={{ minWidth }}>
        <caption className="sr-only">{caption}</caption>
        <thead>
          <tr className="border-b border-slate-200 text-left text-xs text-ink-500">
            {head.map((h, i) => (
              <th key={i} scope="col" className={cn("py-2.5 font-medium first:pl-5 last:pr-5 px-3", h.align === "right" && "text-right")}>
                {h.hidden ? <span className="sr-only">{h.label}</span> : h.label}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100">{children}</tbody>
      </table>
    </div>
  );
}

export function Cell({ children, align, className }: { children?: ReactNode; align?: "right"; className?: string }) {
  return <td className={cn("px-3 py-3 first:pl-5 last:pr-5", align === "right" && "text-right tabular-nums", className)}>{children}</td>;
}

export function plural(n: number, one: string, many = `${one}s`): string {
  return `${n} ${n === 1 ? one : many}`;
}
