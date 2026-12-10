import Link from "next/link";
import { Cell, DashboardSection, DashboardTable, FigureStrip, plural, TaskList, type Task } from "@/components/ui/Dashboard";
import { formatDate, formatDateTime } from "@/lib/format";
import { hasRole } from "@/server/auth";
import type { SessionUser } from "@/server/session";
import { getStatusCounts } from "@/features/facilities/data";
import { categoryLabel, getMyRequests, getReviewQueue } from "@/features/exchange/data";
import { addDays, kigaliToday } from "@/features/hotelops/time";
import { getCompliance } from "./data";

const DAY_COLOURS: Record<string, string> = {
  SUBMITTED: "bg-brand-600", AMENDED: "bg-sky-600", LATE: "bg-amber-500", MISSING: "bg-red-600", DUE: "bg-amber-200",
};

/** RNP home: reporting compliance in the user's jurisdiction over the last 7 days, and information requests. */
export async function RnpDashboard({ user }: { user: SessionUser }) {
  const reviewer = hasRole(user, "RNP_SUPERVISOR");
  const to = addDays(kigaliToday(), -1);
  const from = addDays(to, -6);
  const [counts, compliance, mine, queue] = await Promise.all([
    getStatusCounts(), getCompliance(from, to), getMyRequests(0), reviewer ? getReviewQueue() : Promise.resolve([]),
  ]);

  const expected = compliance.reduce((n, r) => n + (r.expected ?? 0), 0);
  const onTime = compliance.reduce((n, r) => n + (r.onTime ?? 0) + (r.amended ?? 0), 0);
  const missing = compliance.reduce((n, r) => n + (r.missing ?? 0), 0);
  const late = compliance.reduce((n, r) => n + (r.late ?? 0), 0);
  const rate = expected > 0 ? Math.round((onTime / expected) * 100) : null;
  const pendingMine = (mine.items ?? []).filter((r) => r.status === "SUBMITTED");
  const worst = [...compliance].sort((a, b) => (b.missing ?? 0) - (a.missing ?? 0) || (b.late ?? 0) - (a.late ?? 0));

  const tasks: Task[] = [
    ...queue.map((r) => ({
      key: `review-${r.id}`, href: `/rnp/requests/${r.id}`, action: "Review",
      text: <>Request <span className="font-mono">{r.reference}</span> from {r.requesterUsername} ({categoryLabel(r.category)}),
        due {formatDateTime(r.reviewDeadline)}.</>,
    })),
    ...worst.filter((r) => (r.missing ?? 0) > 0).slice(0, 5).map((r) => ({
      key: `missing-${r.facility?.id}`, href: `/rnp/reporting/${r.facility?.id}?days=7`, action: "View reports",
      text: `${r.facility?.name} (${r.facility?.districtName}): ${plural(r.missing!, "daily report")} missing this week.`,
    })),
  ];

  return (
    <div className="space-y-8">
      <FigureStrip label="Your jurisdiction" items={[
        { label: "Active facilities", value: counts.byStatus?.ACTIVE ?? 0, detail: `${counts.total ?? 0} registered in total`,
          href: "/rnp/facilities?status=ACTIVE" },
        { label: "Reports on time", value: rate === null ? "—" : `${rate}%`, detail: `${onTime} of ${expected} expected, last 7 days`,
          href: "/rnp/reporting" },
        { label: "Missing reports", value: missing, warn: missing > 0, detail: late > 0 ? `${late} more submitted late` : "Last 7 days",
          href: "/rnp/reporting" },
        reviewer
          ? { label: "Requests to review", value: queue.length, warn: queue.length > 0, detail: "Waiting for a supervisor", href: "/rnp/requests" }
          : { label: "My open requests", value: pendingMine.length, detail: "Waiting for review", href: "/rnp/requests" },
      ]} />

      <DashboardSection title="Needs attention">
        <TaskList tasks={tasks} empty="Nothing outstanding. Every facility has reported this week and no requests are waiting." />
      </DashboardSection>

      <DashboardSection title={`Reporting this week · ${formatDate(from)} to ${formatDate(to)}`}
        link={{ href: "/rnp/reporting", label: "Full compliance report" }}>
        {compliance.length === 0 ? (
          <p className="rounded-xl border border-slate-200 bg-white px-5 py-4 text-sm text-ink-500">No active facilities in your jurisdiction.</p>
        ) : (
          <DashboardTable caption="Reporting compliance by facility, last 7 days" minWidth={600} head={[
            { label: "Facility" }, { label: "On time", align: "right" }, { label: "Late", align: "right" },
            { label: "Missing", align: "right" }, { label: "Last 7 days" },
          ]}>
            {worst.slice(0, 8).map((r) => (
              <tr key={r.facility?.id}>
                <Cell>
                  <Link href={`/rnp/reporting/${r.facility?.id}?days=7`} className="font-medium text-ink-900 hover:underline">{r.facility?.name}</Link>
                  <span className="mt-0.5 block text-xs text-ink-500">{r.facility?.facilityCode} · {r.facility?.districtName}</span>
                </Cell>
                <Cell align="right">{(r.onTime ?? 0) + (r.amended ?? 0)}</Cell>
                <Cell align="right">{r.late ?? 0}</Cell>
                <Cell align="right" className={(r.missing ?? 0) > 0 ? "font-semibold text-red-700" : undefined}>{r.missing ?? 0}</Cell>
                <Cell>
                  <span className="flex gap-0.5" role="img"
                    aria-label={(r.days ?? []).slice(0, 7).map((d) => `${d.date} ${d.status?.toLowerCase()}`).join(", ")}>
                    {(r.days ?? []).slice(0, 7).map((d) => (
                      <span key={d.date} title={`${formatDate(d.date)}: ${d.status?.toLowerCase()}`}
                        className={`h-4 w-2.5 rounded-sm ${DAY_COLOURS[d.status ?? ""] ?? "bg-slate-200"}`} />
                    ))}
                  </span>
                </Cell>
              </tr>
            ))}
          </DashboardTable>
        )}
        <p className="mt-2 text-xs text-ink-500">
          Figures are hotel-reported counts. Guest and stay details are available only through a reviewed information request.
        </p>
      </DashboardSection>
    </div>
  );
}
