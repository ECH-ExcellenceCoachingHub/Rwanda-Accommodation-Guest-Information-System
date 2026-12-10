import Link from "next/link";
import { LinkButton } from "@/components/ui/Button";
import { Alert, EmptyState, SyntheticDataNotice } from "@/components/ui/Feedback";
import { Card, DescriptionList, PageHeader, StatTile } from "@/components/ui/Layout";
import { Table, Td } from "@/components/ui/Table";
import { StatusBadge } from "@/components/ui/Badge";
import { formatDateTime, humanize } from "@/lib/format";
import { hasRole, requireUser } from "@/server/auth";
import { kigaliToday } from "@/features/hotelops/time";
import { getOverview, getReview, getReviews, getTrend, OUTCOMES, type BusinessMonth } from "./data";
import { NoteForm, OpenReviewButton, OutcomeForm } from "./ReviewForms";

type SearchParams = Promise<Record<string, string | string[] | undefined>>;

function one(params: Record<string, string | string[] | undefined>, key: string): string | undefined {
  const v = params[key];
  return typeof v === "string" ? v : undefined;
}

/** Months that have started, newest first: the current one (partial, up to yesterday) and the five before. */
function recentMonths(): string[] {
  const today = kigaliToday();
  const [y, m] = today.split("-").map(Number);
  const months: string[] = [];
  for (let i = 0; i < 6; i++) {
    const d = new Date(Date.UTC(y, m - 1 - i, 1));
    months.push(d.toISOString().slice(0, 7));
  }
  return today.endsWith("-01") ? months.slice(1) : months;
}

const SOURCE_NOTE = "Derived = calculated from individual stay records. Reported = submitted in the facilities' daily reports. " +
  "Declared = RRA declaration information from the declaration interface. Differences and indicators are calculated and " +
  "only suggest a human review; occupancy is not revenue and no tax liability is calculated.";

function signed(n?: number | null) {
  if (n === undefined || n === null) return "—";
  return n > 0 ? `+${n}` : `${n}`;
}

/** /rra/tax - the monthly overview per taxpayer. */
export async function TaxOverviewPage({ searchParams }: { searchParams: SearchParams }) {
  await requireUser("rra", "/rra/tax");
  const months = recentMonths();
  const requested = one(await searchParams, "month");
  const month = requested && months.includes(requested) ? requested : months[0];
  const rows = await getOverview(month);
  const suggested = rows.filter((r) => r.reviewSuggested).length;
  const illustrative = rows.find((r) => r.declaration?.illustrative)?.declaration?.source;
  const sum = (k: "derivedRoomNights" | "reportedRoomNights") => rows.reduce((n, r) => n + (r[k] ?? 0), 0);
  return (
    <div className="space-y-6">
      <PageHeader title="Tax intelligence" description="Room-night analysis per taxpayer. Counts only; no guest data."
        actions={<LinkButton variant="secondary" href="/rra/tax/reviews">Reviews</LinkButton>} />
      <nav aria-label="Month" className="flex flex-wrap gap-2">
        {months.map((m) => <LinkButton key={m} href={`/rra/tax?month=${m}`} variant={m === month ? "primary" : "secondary"}
          aria-current={m === month ? "true" : undefined}>{m}</LinkButton>)}
      </nav>
      {rows[0]?.partial && <Alert tone="info">This month is in progress: figures cover the days up to yesterday.</Alert>}
      {illustrative && <SyntheticDataNotice source={illustrative} />}
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        <StatTile label="Taxpayers" value={rows.length} />
        <StatTile label="Room-nights derived" value={sum("derivedRoomNights")} note="From stay records" />
        <StatTile label="Room-nights reported" value={sum("reportedRoomNights")} note="From daily reports" />
        <StatTile label="Review suggested" value={suggested} note="Indicators only, not findings" />
      </div>
      <p className="text-sm text-slate-600">{SOURCE_NOTE}</p>
      {rows.length === 0 ? <EmptyState title="No operating facilities for this month" /> : (
        <div className="overflow-x-auto">
          <Table caption="Room-nights by taxpayer" head={["Taxpayer", "Derived", "Reported", "Coverage", "Declared", "Reported − derived", "Declared − reported", "Indicators"]}>
            {rows.map((r) => (
              <tr key={r.businessId}>
                <Td>
                  <Link className="font-medium text-navy-700 hover:underline" href={`/rra/tax/businesses/${r.businessId}`}>{r.businessName}</Link>
                  <span className="block font-mono text-xs text-slate-500">TIN {r.tin} · {r.facilities} facilit{r.facilities === 1 ? "y" : "ies"}</span>
                </Td>
                <Td className="text-right tabular-nums">{r.derivedRoomNights}</Td>
                <Td className="text-right tabular-nums">{r.reportedRoomNights}</Td>
                <Td className="text-right tabular-nums">{r.reportingCoveragePct}%</Td>
                <Td className="text-right tabular-nums">{r.declaration?.declaredRoomNights ?? <span className="text-xs text-slate-500">{humanize(r.declaration?.status)}</span>}</Td>
                <Td className="text-right tabular-nums">{signed(r.reportedMinusDerived)}</Td>
                <Td className="text-right tabular-nums">{signed(r.declaredMinusReported)}</Td>
                <Td>
                  {(r.indicators ?? []).length === 0 ? <span className="text-xs text-slate-500">None</span> : (
                    <ul className="space-y-0.5">
                      {r.indicators!.map((i) => <li key={i.code} title={i.explanation}
                        className={`text-xs ${i.suggestsReview ? "font-medium text-amber-800" : "text-slate-600"}`}>{humanize(i.code)}</li>)}
                    </ul>
                  )}
                </Td>
              </tr>
            ))}
          </Table>
        </div>
      )}
    </div>
  );
}

/** /rra/tax/businesses/[id] - six-month trend and review entry point. */
export async function BusinessTaxPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  await requireUser("rra", `/rra/tax/businesses/${id}`);
  const trend = await getTrend(id, 6);
  const latest: BusinessMonth = trend[trend.length - 1];
  const max = Math.max(1, ...trend.flatMap((m) => [m.derivedRoomNights ?? 0, m.reportedRoomNights ?? 0, m.declaration?.declaredRoomNights ?? 0]));
  return (
    <div className="space-y-6">
      <PageHeader title={latest.businessName ?? "Taxpayer"} description={`TIN ${latest.tin} · ${latest.facilities} facilities`}
        actions={<LinkButton variant="ghost" href="/rra/tax">Overview</LinkButton>} />
      <p className="text-sm text-slate-600">{SOURCE_NOTE}</p>
      <Card title="Room-nights, last six months">
        <ul className="space-y-4" aria-label="Monthly room-nights by source">
          {trend.map((m) => (
            <li key={m.period} className="grid grid-cols-[5rem_minmax(0,1fr)] gap-3">
              <span className="pt-0.5 text-sm font-medium tabular-nums">{m.period}{m.partial ? "*" : ""}</span>
              <div className="space-y-1">
                {[
                  { label: "Derived", value: m.derivedRoomNights ?? 0, cls: "bg-navy-700" },
                  { label: "Reported", value: m.reportedRoomNights ?? 0, cls: "bg-brand-600" },
                  { label: "Declared", value: m.declaration?.declaredRoomNights, cls: "bg-amber-500" },
                ].map((b) => (
                  <div key={b.label} className="flex items-center gap-2 text-xs">
                    <span className="w-16 text-slate-600">{b.label}</span>
                    {b.value === undefined || b.value === null
                      ? <span className="text-slate-500">{humanize(m.declaration?.status)}</span>
                      : <><span className={`h-3 rounded-sm ${b.cls}`} style={{ width: `${Math.max(1, (b.value / max) * 100)}%` }} /><span className="tabular-nums">{b.value}</span></>}
                  </div>
                ))}
              </div>
            </li>
          ))}
        </ul>
        <p className="mt-3 text-xs text-slate-500">* Month in progress, up to yesterday.</p>
      </Card>
      <Card title="Human review">
        <Table caption="Indicators by month" head={["Month", "Indicators", ""]}>
          {[...trend].reverse().map((m) => (
            <tr key={m.period}>
              <Td className="tabular-nums">{m.period}</Td>
              <Td>{(m.indicators ?? []).map((i) => humanize(i.code)).join(", ") || "None"}</Td>
              <Td>{m.activeReviewId
                ? <Link className="text-navy-700 underline" href={`/rra/tax/reviews/${m.activeReviewId}`}>Open review</Link>
                : <OpenReviewButton businessId={id} period={m.period!} />}</Td>
            </tr>
          ))}
        </Table>
      </Card>
    </div>
  );
}

/** /rra/tax/reviews */
export async function ReviewsPage({ searchParams }: { searchParams: SearchParams }) {
  await requireUser("rra", "/rra/tax/reviews");
  const closed = one(await searchParams, "closed") === "true";
  const reviews = await getReviews(closed);
  return (
    <>
      <PageHeader title="Tax reviews" description="Only an outcome confirmed by an RRA supervisor is a verified finding."
        actions={<LinkButton variant="ghost" href="/rra/tax">Overview</LinkButton>} />
      <nav aria-label="Review status" className="mb-4 flex gap-2">
        <LinkButton href="/rra/tax/reviews" variant={closed ? "secondary" : "primary"}>Open</LinkButton>
        <LinkButton href="/rra/tax/reviews?closed=true" variant={closed ? "primary" : "secondary"}>Closed (findings)</LinkButton>
      </nav>
      {reviews.length === 0 ? <EmptyState title={closed ? "No closed reviews" : "No open reviews"} /> : (
        <Table caption="Tax reviews" head={["Reference", "Month", "Indicators", "Status", "Outcome"]}>
          {reviews.map((r) => (
            <tr key={r.id}>
              <Td><Link className="font-mono font-medium text-navy-700 hover:underline" href={`/rra/tax/reviews/${r.id}`}>{r.reference}</Link></Td>
              <Td className="tabular-nums">{r.period}</Td>
              <Td>{(r.indicators ?? []).map(humanize).join(", ") || "None"}</Td>
              <Td><StatusBadge status={r.status} /></Td>
              <Td>{humanize(r.outcome ?? r.proposedOutcome)}{!r.outcome && r.proposedOutcome ? " (proposed)" : ""}</Td>
            </tr>
          ))}
        </Table>
      )}
    </>
  );
}

const DONE: Record<string, string> = {
  opened: "Review opened. The figures below are a snapshot taken now.",
  proposal: "Outcome proposed. An RRA supervisor other than you must confirm it.",
  decision: "Outcome confirmed. This is now a verified finding.",
};

/** /rra/tax/reviews/[id] */
export async function ReviewPage({ params, searchParams }: { params: Promise<{ id: string }>; searchParams: SearchParams }) {
  const { id } = await params;
  const user = await requireUser("rra", `/rra/tax/reviews/${id}`);
  const done = one(await searchParams, "done");
  const d = await getReview(id);
  const r = d.review!;
  return (
    <div className="space-y-6">
      <PageHeader title={`Review ${r.reference}`} description={`${d.businessName ?? "Taxpayer"} · TIN ${d.tin ?? "—"} · ${r.period}`}
        actions={<LinkButton variant="ghost" href="/rra/tax/reviews">All reviews</LinkButton>} />
      {done && DONE[done] && <Alert tone="success">{DONE[done]}</Alert>}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <Card title="Snapshot when opened" className="lg:col-span-2">
          <DescriptionList items={[
            { label: "Status", value: <StatusBadge status={r.status} /> },
            { label: "Outcome", value: r.outcome ? `${humanize(r.outcome)} (verified)` : r.proposedOutcome ? `${humanize(r.proposedOutcome)} (proposed)` : "—" },
            { label: "Room-nights derived (stay records)", value: r.derivedRoomNights },
            { label: "Room-nights reported (daily reports)", value: r.reportedRoomNights },
            { label: "Reporting coverage", value: `${r.reportingCoveragePct}%` },
            { label: "Room-nights declared", value: r.declaredRoomNights ?? "—" },
            { label: "Declaration source", value: <span className="font-mono text-xs">{r.declarationSource}</span> },
            { label: "Indicators", value: (r.indicators ?? []).map(humanize).join(", ") || "None" },
            { label: "Opened", value: formatDateTime(r.openedAt) },
          ]} />
        </Card>
        <Card title="Next step">
          {d.canPropose && <OutcomeForm id={id} version={r.version ?? 0} step="proposal" outcomes={OUTCOMES} />}
          {d.canDecide && <OutcomeForm id={id} version={r.version ?? 0} step="decision" outcomes={OUTCOMES} proposed={r.proposedOutcome} />}
          {!d.canPropose && !d.canDecide && (
            <p className="text-sm text-slate-600">
              {r.status === "PROPOSED" ? (hasRole(user, "RRA_SUPERVISOR")
                ? "You proposed this outcome; another supervisor must confirm it." : "Waiting for an RRA supervisor to confirm the outcome.")
                : "This review is closed."}
            </p>
          )}
        </Card>
      </div>
      <Card title="Notes and decisions">
        {(d.notes ?? []).length === 0 ? <EmptyState title="No notes yet" /> : (
          <ol className="space-y-3">
            {d.notes!.map((n, i) => (
              <li key={i} className="rounded-md border border-slate-200 p-3 text-sm">
                <p className="text-xs text-slate-500">{humanize(n.kind)} · {n.author} · {formatDateTime(n.createdAt)}</p>
                <p className="mt-1 whitespace-pre-line">{n.body}</p>
              </li>
            ))}
          </ol>
        )}
        {r.status !== "CLOSED" && <div className="mt-4 border-t border-slate-200 pt-4"><NoteForm id={id} /></div>}
      </Card>
    </div>
  );
}
