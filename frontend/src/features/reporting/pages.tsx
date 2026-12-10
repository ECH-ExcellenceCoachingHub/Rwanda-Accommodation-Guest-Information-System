import Link from "next/link";
import { LinkButton } from "@/components/ui/Button";
import { Alert, EmptyState } from "@/components/ui/Feedback";
import { Card, PageHeader } from "@/components/ui/Layout";
import { Table, Td } from "@/components/ui/Table";
import { StatusBadge } from "@/components/ui/Badge";
import { formatDate, formatDateTime } from "@/lib/format";
import { requireUser } from "@/server/auth";
import { getWorkplace } from "@/features/guests/data";
import { FacilityTabs } from "@/features/hotelops/FacilityTabs";
import { addDays, kigaliToday } from "@/features/hotelops/time";
import { FIGURE_LABELS, getCalendar, getCompliance, getFacilityReports, getPreview, type FiguresDto } from "./data";
import { AmendReportForm, SubmitReportForm } from "./ReportForms";

type SearchParams = Promise<Record<string, string | string[] | undefined>>;
const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;

function one(params: Record<string, string | string[] | undefined>, key: string): string | undefined {
  const v = params[key];
  return typeof v === "string" ? v : undefined;
}

const STATUS_HELP: Record<string, string> = {
  OPEN: "Today: report once the day is over",
  DUE: "Due by noon today",
  MISSING: "Not submitted",
  SUBMITTED: "Submitted on time",
  LATE: "Submitted after the deadline",
  AMENDED: "Amended after submission",
};

/** /hotel/facilities/[id]/reports - the last 31 days. */
export async function ReportsPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  await requireUser("hotel", `/hotel/facilities/${id}/reports`);
  const today = kigaliToday();
  const [workplace, days] = await Promise.all([getWorkplace(id), getCalendar(id, addDays(today, -30), today)]);
  const open = days.filter((d) => d.status === "MISSING" || d.status === "DUE").length;
  return (
    <>
      <PageHeader title="Daily reports" description={`${workplace.name} · ${workplace.facilityCode}`} />
      <FacilityTabs id={id} current="reports" />
      <p className="mb-4 text-sm text-slate-600">
        Each day’s figures are calculated from your stay and guest records. Review and submit them by noon the next day.
        If records change later, the facility manager submits an amendment; every version is kept.
      </p>
      {open > 0 && <div className="mb-4"><Alert tone="warning" title={`${open} report${open === 1 ? "" : "s"} to submit`}>Open the day to review its figures.</Alert></div>}
      <Table caption="Daily reports, last 31 days" head={["Day", "Status", ""]}>
        {days.map((d) => (
          <tr key={d.date}>
            <Td>{formatDate(d.date)}</Td>
            <Td><StatusBadge status={d.status} /> <span className="ml-1 text-xs text-slate-500">{STATUS_HELP[d.status ?? ""]}</span></Td>
            <Td>{d.status !== "OPEN" && <Link className="font-medium text-navy-700 hover:underline" href={`/hotel/facilities/${id}/reports/${d.date}`}>
              {d.status === "MISSING" || d.status === "DUE" ? "Review and submit" : "View"}</Link>}</Td>
          </tr>
        ))}
      </Table>
    </>
  );
}

function FiguresTable({ caption, columns }: { caption: string; columns: { title: string; figures?: FiguresDto }[] }) {
  const shown = columns.filter((c) => c.figures);
  return (
    <Table caption={caption} head={["Figure", ...shown.map((c) => c.title)]}>
      {FIGURE_LABELS.map((f) => {
        const values = shown.map((c) => c.figures?.[f.key]);
        const changed = values.length > 1 && values.some((v) => v !== values[0]);
        return (
          <tr key={f.key}>
            <Td><span className="font-medium">{f.label}</span><span className="block text-xs text-slate-500">{f.hint}</span></Td>
            {values.map((v, i) => (
              <Td key={i} className={`text-right tabular-nums ${changed && i === values.length - 1 ? "font-semibold text-amber-800" : ""}`}>{v ?? "—"}</Td>
            ))}
          </tr>
        );
      })}
    </Table>
  );
}

/** /hotel/facilities/[id]/reports/[date] - review, submit or amend one day. */
export async function ReportDayPage({ params, searchParams }: {
  params: Promise<{ id: string; date: string }>; searchParams: SearchParams;
}) {
  const { id, date } = await params;
  const done = one(await searchParams, "done");
  await requireUser("hotel", `/hotel/facilities/${id}/reports/${date}`);
  if (!ISO_DATE.test(date)) return <Alert tone="error">Invalid date.</Alert>;
  const [workplace, p] = await Promise.all([getWorkplace(id), getPreview(id, date)]);
  const report = p.report;
  const current = p.current!;
  return (
    <div className="space-y-6">
      <PageHeader title={`Daily report · ${formatDate(date)}`} description={`${workplace.name} · ${workplace.facilityCode}`}
        actions={<LinkButton variant="ghost" href={`/hotel/facilities/${id}/reports`}>All reports</LinkButton>} />
      {done === "submitted" && <Alert tone="success">Report submitted.</Alert>}
      {done === "amended" && <Alert tone="success">Amendment submitted. The earlier figures are kept in the history.</Alert>}
      {p.blockedReason && <Alert tone="info">{p.blockedReason}</Alert>}
      {report && (
        <Alert tone={p.differs ? "warning" : "success"} title={p.differs ? "Records changed since the last submission" : "Submitted"}>
          Revision {report.currentRevision}, last submitted {formatDateTime(report.lastSubmittedAt)}{report.late ? " (first submission was late)" : ""}.
          {p.differs && (workplace.manager ? " Review the changes and submit an amendment." : " Ask the facility manager to submit an amendment.")}
        </Alert>
      )}
      <Card title="Figures">
        <FiguresTable caption="Report figures" columns={[
          ...(report ? [{ title: `Submitted (rev. ${report.currentRevision})`, figures: report.figures }] : []),
          { title: report ? "From records now" : "From records", figures: current },
        ]} />
        <p className="mt-3 text-xs text-slate-500">Due {formatDateTime(p.dueAt)}. Days are Rwanda calendar days.</p>
      </Card>
      {!report && !p.blockedReason && (
        <Card title="Submit">
          <SubmitReportForm facilityId={id} date={date} reviewed={current} />
        </Card>
      )}
      {report && p.differs && workplace.manager && (
        <Card title="Amend (manager)">
          <AmendReportForm facilityId={id} date={date} expectedRevision={report.currentRevision ?? 1} reviewed={current} />
        </Card>
      )}
      {report && (report.revisions?.length ?? 0) > 0 && (
        <Card title="Submission history">
          <Table caption="Revisions" head={["Revision", "Submitted", "Note or reason"]}>
            {report.revisions!.map((r) => (
              <tr key={r.revision}>
                <Td>{r.revision}</Td>
                <Td>{formatDateTime(r.submittedAt)}</Td>
                <Td>{r.note ?? "—"}</Td>
              </tr>
            ))}
          </Table>
        </Card>
      )}
    </div>
  );
}

// ---- RNP ----------------------------------------------------------------------------------------

const PERIODS = [7, 14, 30];

/** /rnp/reporting - reporting compliance in the officer's jurisdiction. */
export async function CompliancePage({ searchParams }: { searchParams: SearchParams }) {
  await requireUser("rnp", "/rnp/reporting");
  const q = await searchParams;
  const days = PERIODS.includes(Number(one(q, "days"))) ? Number(one(q, "days")) : 7;
  const to = addDays(kigaliToday(), -1);
  const from = addDays(to, -(days - 1));
  const rows = await getCompliance(from, to);
  const sum = (key: "expected" | "missing" | "late") => rows.reduce((n, r) => n + (r[key] ?? 0), 0);
  const totals = { expected: sum("expected"), missing: sum("missing"), late: sum("late") };
  return (
    <>
      <PageHeader title="Reporting compliance" description={`Active facilities in your jurisdiction, ${formatDate(from)} to ${formatDate(to)}`} />
      <nav aria-label="Period" className="mb-4 flex flex-wrap gap-2">
        {PERIODS.map((p) => <LinkButton key={p} href={`/rnp/reporting?days=${p}`} variant={p === days ? "primary" : "secondary"}
          aria-current={p === days ? "true" : undefined}>Last {p} days</LinkButton>)}
      </nav>
      <p className="mb-4 text-sm text-slate-600">
        {rows.length} facilities · {totals.expected} reports expected · {totals.missing} missing · {totals.late} late.
        Figures are hotel-reported counts; guest details are not part of daily reports.
      </p>
      {rows.length === 0 ? <EmptyState title="No active facilities in your jurisdiction" /> : (
        <Table caption="Reporting compliance by facility" head={["Facility", "Expected", "On time", "Late", "Missing", "Amended", "Recent days"]}>
          {rows.map((r) => (
            <tr key={r.facility?.id}>
              <Td>
                <Link className="font-medium text-navy-700 hover:underline" href={`/rnp/reporting/${r.facility?.id}?days=${days}`}>{r.facility?.name}</Link>
                <span className="block text-xs text-slate-500">{r.facility?.facilityCode} · {r.facility?.districtName}</span>
              </Td>
              <Td className="text-right tabular-nums">{r.expected}</Td>
              <Td className="text-right tabular-nums">{r.onTime}</Td>
              <Td className="text-right tabular-nums">{r.late}</Td>
              <Td className={`text-right tabular-nums ${(r.missing ?? 0) > 0 ? "font-semibold text-red-700" : ""}`}>{r.missing}</Td>
              <Td className="text-right tabular-nums">{r.amended}</Td>
              <Td>
                <span className="flex gap-0.5" aria-label="Status of the last 7 days, newest first">
                  {(r.days ?? []).slice(0, 7).map((d) => (
                    <span key={d.date} title={`${d.date}: ${d.status}`} className={`h-4 w-3 rounded-sm ${DAY_COLOURS[d.status ?? ""] ?? "bg-slate-200"}`} />
                  ))}
                </span>
              </Td>
            </tr>
          ))}
        </Table>
      )}
    </>
  );
}

const DAY_COLOURS: Record<string, string> = {
  SUBMITTED: "bg-brand-600", AMENDED: "bg-sky-600", LATE: "bg-amber-500", MISSING: "bg-red-600", DUE: "bg-amber-200",
  NOT_REQUIRED: "bg-slate-200",
};

/** /rnp/reporting/[facilityId] - submitted figures of one facility. */
export async function FacilityReportsPage({ params, searchParams }: { params: Promise<{ facilityId: string }>; searchParams: SearchParams }) {
  const { facilityId } = await params;
  await requireUser("rnp", `/rnp/reporting/${facilityId}`);
  const q = await searchParams;
  const days = PERIODS.includes(Number(one(q, "days"))) ? Number(one(q, "days")) : 7;
  const to = addDays(kigaliToday(), -1);
  const from = addDays(to, -(days - 1));
  const reports = await getFacilityReports(facilityId, from, to);
  return (
    <div className="space-y-6">
      <PageHeader title="Submitted daily reports" description={`${formatDate(from)} to ${formatDate(to)} · hotel-reported figures`}
        actions={<><LinkButton variant="ghost" href={`/rnp/facilities/${facilityId}`}>Facility</LinkButton>
          <LinkButton variant="ghost" href={`/rnp/reporting?days=${days}`}>Compliance</LinkButton></>} />
      {reports.length === 0 ? <EmptyState title="No reports submitted in this period" /> : (
        <div className="overflow-x-auto">
          <Table caption="Submitted figures by day" head={["Figure", ...reports.map((r) => formatDate(r.date))]}>
            {FIGURE_LABELS.map((f) => (
              <tr key={f.key}>
                <Td className="whitespace-nowrap font-medium">{f.label}</Td>
                {reports.map((r) => <Td key={r.id} className="text-right tabular-nums">{r.figures?.[f.key]}</Td>)}
              </tr>
            ))}
            <tr>
              <Td className="font-medium">Status</Td>
              {reports.map((r) => <Td key={r.id}><StatusBadge status={r.status === "AMENDED" ? "AMENDED" : r.late ? "LATE" : "SUBMITTED"} /></Td>)}
            </tr>
          </Table>
        </div>
      )}
    </div>
  );
}
