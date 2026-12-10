import Link from "next/link";
import { StatusBadge } from "@/components/ui/Badge";
import { Cell, DashboardSection, DashboardTable, FigureStrip, TaskList, type Task } from "@/components/ui/Dashboard";
import { humanize } from "@/lib/format";
import { hasRole } from "@/server/auth";
import type { SessionUser } from "@/server/session";
import { getStatusCounts } from "@/features/facilities/data";
import { addDays, kigaliToday } from "@/features/hotelops/time";
import { getOverview, getReviews } from "./data";

/** The month being analysed: the current one, or the previous one on the 1st (when no day has closed yet). */
function currentPeriod(): { month: string; partial: boolean } {
  const today = kigaliToday();
  return today.endsWith("-01")
    ? { month: addDays(today, -1).slice(0, 7), partial: false }
    : { month: today.slice(0, 7), partial: true };
}

function monthName(period: string): string {
  const [y, m] = period.split("-").map(Number);
  return new Intl.DateTimeFormat("en-GB", { month: "long", year: "numeric", timeZone: "UTC" }).format(new Date(Date.UTC(y, m - 1, 1)));
}

/** RRA home: this month's room-night indicators per taxpayer and the reviews in progress. */
export async function RraDashboard({ user }: { user: SessionUser }) {
  const supervisor = hasRole(user, "RRA_SUPERVISOR");
  const { month, partial } = currentPeriod();
  const [counts, rows, reviews] = await Promise.all([getStatusCounts(), getOverview(month), getReviews(false)]);

  const suggested = rows.filter((r) => r.reviewSuggested && !r.activeReviewId);
  const derived = rows.reduce((n, r) => n + (r.derivedRoomNights ?? 0), 0);
  const reported = rows.reduce((n, r) => n + (r.reportedRoomNights ?? 0), 0);
  const coverage = rows.length > 0 ? Math.round(rows.reduce((n, r) => n + (r.reportingCoveragePct ?? 0), 0) / rows.length) : null;
  const proposed = reviews.filter((r) => r.status === "PROPOSED");

  const tasks: Task[] = [
    ...(supervisor ? proposed.map((r) => ({
      key: `confirm-${r.id}`, href: `/rra/tax/reviews/${r.id}`, action: "Confirm outcome",
      text: <>Review <span className="font-mono">{r.reference}</span> ({r.period}): outcome “{humanize(r.proposedOutcome)}” proposed,
        waiting for a second supervisor.</>,
    })) : []),
    ...suggested.slice(0, 6).map((r) => ({
      key: `suggest-${r.businessId}`, href: `/rra/tax/businesses/${r.businessId}`, action: "Look into it",
      text: <>{r.businessName} <span className="font-mono text-xs text-ink-500">TIN {r.tin}</span>:{" "}
        {(r.indicators ?? []).filter((i) => i.suggestsReview).map((i) => humanize(i.code).toLowerCase()).join(", ")}.</>,
    })),
  ];
  if (suggested.length > 6) {
    tasks.push({ key: "more", href: `/rra/tax?month=${month}`, action: "Open overview",
      text: `${suggested.length - 6} more taxpayers have indicators that suggest a review.` });
  }

  return (
    <div className="space-y-8">
      <FigureStrip label={`Accommodation sector, ${monthName(month)}`} items={[
        { label: "Operating facilities", value: counts.byStatus?.ACTIVE ?? 0, detail: `${rows.length} taxpayers`, href: "/rra/facilities?status=ACTIVE" },
        { label: "Room-nights", value: derived.toLocaleString("en-GB"), detail: `${reported.toLocaleString("en-GB")} reported by facilities`,
          href: `/rra/tax?month=${month}` },
        { label: "Reporting coverage", value: coverage === null ? "—" : `${coverage}%`, detail: "Average across taxpayers" },
        { label: "Review suggested", value: suggested.length, warn: suggested.length > 0, detail: "Indicators, not findings",
          href: `/rra/tax?month=${month}` },
      ]} />

      <DashboardSection title="Needs attention">
        <TaskList tasks={tasks} empty="No indicators suggest a review this month, and no outcomes are waiting for confirmation." />
      </DashboardSection>

      <DashboardSection title="Reviews in progress" link={{ href: "/rra/tax/reviews", label: "All reviews" }}>
        {reviews.length === 0 ? (
          <p className="rounded-xl border border-slate-200 bg-white px-5 py-4 text-sm text-ink-500">No open reviews.</p>
        ) : (
          <DashboardTable caption="Open tax reviews" head={[
            { label: "Reference" }, { label: "Month" }, { label: "Indicators" }, { label: "Status" },
          ]}>
            {reviews.slice(0, 8).map((r) => (
              <tr key={r.id}>
                <Cell><Link href={`/rra/tax/reviews/${r.id}`} className="font-mono font-medium text-ink-900 hover:underline">{r.reference}</Link></Cell>
                <Cell className="tabular-nums">{r.period}</Cell>
                <Cell className="text-ink-700">{(r.indicators ?? []).map(humanize).join(", ") || "None"}</Cell>
                <Cell><StatusBadge status={r.status} /></Cell>
              </tr>
            ))}
          </DashboardTable>
        )}
      </DashboardSection>

      <p className="text-xs text-ink-500">
        {partial && "This month is in progress: figures cover the days up to yesterday. "}
        Room-nights are derived from stay records. Occupancy is not revenue: indicators only suggest a human review, and only an
        outcome confirmed by an RRA supervisor is a finding.
      </p>
    </div>
  );
}
