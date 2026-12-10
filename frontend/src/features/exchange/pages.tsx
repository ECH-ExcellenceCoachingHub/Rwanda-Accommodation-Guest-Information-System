import Link from "next/link";
import { LinkButton } from "@/components/ui/Button";
import { Alert, EmptyState } from "@/components/ui/Feedback";
import { Card, DescriptionList, PageHeader } from "@/components/ui/Layout";
import { Pagination, Table, Td } from "@/components/ui/Table";
import { StatusBadge } from "@/components/ui/Badge";
import { formatDate, formatDateTime, humanize } from "@/lib/format";
import { hasRole, requireUser, type Portal } from "@/server/auth";
import { addDays, kigaliToday } from "@/features/hotelops/time";
import { CATEGORIES, categoryLabel, getAllRequests, getDelivery, getMyRequests, getRequest, getReviewQueue, type RequestView } from "./data";
import { DecisionForm, NewRequestForm, WithdrawButton } from "./RequestForms";

type SearchParams = Promise<Record<string, string | string[] | undefined>>;
type InstitutionPortal = Extract<Portal, "rnp" | "rra">;

function one(params: Record<string, string | string[] | undefined>, key: string): string | undefined {
  const v = params[key];
  return typeof v === "string" ? v : undefined;
}

function subject(r: RequestView): string {
  return r.category === "GUEST_STAY_HISTORY"
    ? `${humanize(r.subjectDocumentType)} · ${r.subjectIssuingCountry} · ${r.subjectDocumentMasked}`
    : "Facility";
}

function RequestTable({ caption, rows, base, showRequester }: { caption: string; rows: RequestView[]; base: string; showRequester?: boolean }) {
  return (
    <Table caption={caption} head={["Reference", "Category", ...(showRequester ? ["Requested by"] : []), "Period", "Submitted", "Status"]}>
      {rows.map((r) => (
        <tr key={r.id}>
          <Td><Link className="font-mono font-medium text-navy-700 hover:underline" href={`${base}/${r.id}`}>{r.reference}</Link></Td>
          <Td>{categoryLabel(r.category)}<span className="block text-xs text-slate-500">{subject(r)}</span></Td>
          {showRequester && <Td>{r.requesterUsername}<span className="block text-xs text-slate-500">{r.requesterInstitution}</span></Td>}
          <Td>{formatDate(r.periodFrom)} – {formatDate(r.periodTo)}</Td>
          <Td>{formatDateTime(r.submittedAt)}</Td>
          <Td><StatusBadge status={r.status} /></Td>
        </tr>
      ))}
    </Table>
  );
}

/** /{rnp|rra}/requests - my requests and, for reviewers, the review queue. */
export async function RequestsPage({ portal, searchParams }: { portal: InstitutionPortal; searchParams: SearchParams }) {
  const user = await requireUser(portal, `/${portal}/requests`);
  const page = Math.max(0, Number.parseInt(one(await searchParams, "page") ?? "0", 10) || 0);
  const base = `/${portal}/requests`;
  const [mine, queue] = await Promise.all([getMyRequests(page), getReviewQueue()]);
  const reviewer = hasRole(user, "RNP_SUPERVISOR");
  return (
    <div className="space-y-6">
      <PageHeader title="Information requests" actions={<LinkButton href={`${base}/new`}>New request</LinkButton>}
        description="Guest and stay-level data is available only through a reviewed request with a stated purpose and legal basis." />
      {reviewer && (
        <Card title={`Waiting for your review (${queue.length})`}>
          {queue.length === 0 ? <EmptyState title="Nothing to review" /> : <RequestTable caption="Requests to review" rows={queue} base={base} showRequester />}
        </Card>
      )}
      <Card title="My requests">
        {(mine.items ?? []).length === 0 ? <EmptyState title="You have not submitted any requests" /> : (
          <>
            <RequestTable caption="My requests" rows={mine.items ?? []} base={base} />
            <Pagination page={mine.page ?? 0} totalPages={mine.totalPages ?? 1} totalItems={mine.totalItems ?? 0}
              hrefFor={(p) => `${base}?page=${p}`} />
          </>
        )}
      </Card>
    </div>
  );
}

/** /{rnp|rra}/requests/new */
export async function NewRequestPage({ portal, searchParams }: { portal: InstitutionPortal; searchParams: SearchParams }) {
  await requireUser(portal, `/${portal}/requests/new`);
  const facilityCode = one(await searchParams, "facility")?.slice(0, 20);
  const categories = portal === "rra" ? CATEGORIES.filter((c) => c.value === "FACILITY_STAY_RECORDS") : CATEGORIES;
  const today = kigaliToday();
  return (
    <>
      <PageHeader title="New information request" actions={<LinkButton variant="ghost" href={`/${portal}/requests`}>All requests</LinkButton>} />
      <Card>
        <p className="mb-5 text-sm text-slate-600">
          A supervisor with jurisdiction reviews your request. If approved, you can open the data until the approval
          expires; every opening is logged and visible to security auditors.
        </p>
        <NewRequestForm categories={categories} today={today} defaultFrom={addDays(today, -30)} facilityCode={facilityCode} />
      </Card>
    </>
  );
}

const DONE: Record<string, string> = {
  submitted: "Request submitted for review.",
  decided: "Decision recorded.",
  withdrawn: "Request withdrawn.",
};

/** /{rnp|rra|admin}/requests/[id] */
export async function RequestDetailPage({ portal, params, searchParams }: {
  portal: Portal; params: Promise<{ id: string }>; searchParams: SearchParams;
}) {
  const { id } = await params;
  await requireUser(portal, `/${portal}/requests/${id}`);
  const done = one(await searchParams, "done");
  const d = await getRequest(id);
  const r = d.request!;
  const base = `/${portal}/requests`;
  return (
    <div className="space-y-6">
      <PageHeader title={`Request ${r.reference}`} description={categoryLabel(r.category)}
        actions={<LinkButton variant="ghost" href={base}>All requests</LinkButton>} />
      {done && DONE[done] && <Alert tone="success">{DONE[done]}</Alert>}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <Card title="Request" className="lg:col-span-2">
          <DescriptionList items={[
            { label: "Status", value: <StatusBadge status={r.status} /> },
            { label: "Requested by", value: `${r.requesterUsername ?? "—"} (${r.requesterInstitution})` },
            { label: "Subject", value: r.category === "GUEST_STAY_HISTORY" ? subject(r)
              : d.facility ? `${d.facility.name} · ${d.facility.facilityCode}` : "Facility outside your registry view" },
            { label: "Period", value: `${formatDate(r.periodFrom)} – ${formatDate(r.periodTo)}` },
            { label: "Purpose", value: r.purpose },
            { label: "Legal basis", value: r.legalBasis },
            { label: "Submitted", value: formatDateTime(r.submittedAt) },
            { label: r.status === "APPROVED" ? "Data available until" : "Review deadline",
              value: formatDateTime(r.status === "APPROVED" ? r.validUntil : r.reviewDeadline) },
          ]} />
        </Card>
        <Card title="Next step">
          <div className="space-y-4 text-sm text-slate-700">
            {d.canAccessData && (
              <>
                <p>Approved. Opening the data is logged.</p>
                <LinkButton href={`${base}/${id}/data`}>Open approved data</LinkButton>
              </>
            )}
            {d.canReview && <DecisionForm id={id} version={r.version ?? 0} />}
            {d.canWithdraw && <WithdrawButton id={id} version={r.version ?? 0} />}
            {!d.canAccessData && !d.canReview && !d.canWithdraw && <p>No action is available to you for this request.</p>}
          </div>
        </Card>
      </div>
      <Card title="Decisions">
        {(d.decisions ?? []).length === 0 ? <EmptyState title="No decision yet" /> : (
          <Table caption="Decisions" head={["When", "Decision", "By", "Note"]}>
            {d.decisions!.map((x, i) => (
              <tr key={i}><Td>{formatDateTime(x.decidedAt)}</Td><Td><StatusBadge status={x.decision} /></Td><Td>{x.decidedBy}</Td><Td>{x.note ?? "—"}</Td></tr>
            ))}
          </Table>
        )}
      </Card>
      <Card title="Access log">
        {(d.accessLog ?? []).length === 0 ? <EmptyState title="The data has not been opened" /> : (
          <Table caption="Data access log" head={["When", "By", "Records"]}>
            {d.accessLog!.map((a, i) => (
              <tr key={i}><Td>{formatDateTime(a.accessedAt)}</Td><Td>{a.accessedBy}</Td><Td className="text-right tabular-nums">{a.recordsReturned}</Td></tr>
            ))}
          </Table>
        )}
      </Card>
    </div>
  );
}

/** /{rnp|rra}/requests/[id]/data - the approved data; this page view is an audited access. */
export async function RequestDataPage({ portal, params }: { portal: InstitutionPortal; params: Promise<{ id: string }> }) {
  const { id } = await params;
  await requireUser(portal, `/${portal}/requests/${id}/data`);
  const data = await getDelivery(id);
  const back = <LinkButton variant="ghost" href={`/${portal}/requests/${id}`}>Request</LinkButton>;
  if ("unavailable" in data) {
    return <><PageHeader title="Approved data" actions={back} /><Alert tone="warning">{data.unavailable}</Alert></>;
  }
  const stays = data.stays ?? [];
  return (
    <div className="space-y-6">
      <PageHeader title={`Approved data · ${data.reference}`} description={categoryLabel(data.category)} actions={back} />
      <Alert tone="info">
        This access was logged. Use the information only for the stated purpose. Available until {formatDateTime(data.validUntil)}.
      </Alert>
      {data.category === "GUEST_STAY_HISTORY" && (
        <Card title="Person">
          {data.guest ? (
            <DescriptionList items={[
              { label: "Name", value: data.guest.displayName },
              { label: "Document", value: `${humanize(data.guest.documentType)} · ${data.guest.issuingCountry} · ${data.guest.documentNumberMasked}` },
              { label: "Nationality", value: data.guest.nationality },
              { label: "Identity", value: <StatusBadge status={data.guest.verificationStatus} /> },
            ]} />
          ) : <EmptyState title="No guest record exists for this document" />}
        </Card>
      )}
      <Card title={`Stays (${stays.length})`}>
        {stays.length === 0 ? <EmptyState title="No stays in the approved period and scope" /> : (
          <Table caption="Stays" head={["Facility", "Checked in", "Checked out", "Rooms", "Nights", "Purpose", ...(data.category === "FACILITY_STAY_RECORDS" ? ["Nationality"] : [])]}>
            {stays.map((s) => (
              <tr key={s.stayId}>
                <Td>{s.facility?.name}<span className="block text-xs text-slate-500">{s.facility?.facilityCode} · {s.facility?.districtName}</span></Td>
                <Td>{formatDateTime(s.checkedInAt)}</Td>
                <Td>{s.checkedOutAt ? formatDateTime(s.checkedOutAt) : <StatusBadge status={s.status} />}</Td>
                <Td>{(s.roomNumbers ?? []).join(", ")}</Td>
                <Td className="text-right tabular-nums">{s.roomNights}</Td>
                <Td>{humanize(s.purpose)}</Td>
                {data.category === "FACILITY_STAY_RECORDS" && <Td>{s.guestNationality ?? "—"}</Td>}
              </tr>
            ))}
          </Table>
        )}
      </Card>
    </div>
  );
}

/** /admin/requests - every request (metadata only), for security auditors. */
export async function AuditRequestsPage({ searchParams }: { searchParams: SearchParams }) {
  await requireUser("admin", "/admin/requests");
  const page = Math.max(0, Number.parseInt(one(await searchParams, "page") ?? "0", 10) || 0);
  const all = await getAllRequests(page);
  return (
    <>
      <PageHeader title="Information requests" description="All institutional requests, decisions and data access. Auditors never see the data itself." />
      {(all.items ?? []).length === 0 ? <EmptyState title="No requests yet" /> : (
        <>
          <RequestTable caption="All information requests" rows={all.items ?? []} base="/admin/requests" showRequester />
          <Pagination page={all.page ?? 0} totalPages={all.totalPages ?? 1} totalItems={all.totalItems ?? 0}
            hrefFor={(p) => `/admin/requests?page=${p}`} />
        </>
      )}
    </>
  );
}
