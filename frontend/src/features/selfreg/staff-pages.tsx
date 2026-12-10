import Link from "next/link";
import { LinkButton } from "@/components/ui/Button";
import { Alert, EmptyState } from "@/components/ui/Feedback";
import { Card, DescriptionList, PageHeader } from "@/components/ui/Layout";
import { Pagination, Table, Td } from "@/components/ui/Table";
import { StatusBadge } from "@/components/ui/Badge";
import { formatDate, formatDateTime, humanize } from "@/lib/format";
import { requireUser } from "@/server/auth";
import { documentLabel, getCountries, getWorkplace } from "@/features/guests/data";
import { FacilityTabs } from "@/features/hotelops/FacilityTabs";
import { kigaliToday } from "@/features/hotelops/time";
import { getArrival, getQrHistory, getQrLink, getQueue, QUEUE_STATUSES, type QueueStatus } from "./staff";
import { AcceptArrivalForm, GenerateQrButton, RejectArrivalForm, RevokeQrForm } from "./StaffForms";

type SearchParams = Promise<Record<string, string | string[] | undefined>>;

function one(params: Record<string, string | string[] | undefined>, key: string): string | undefined {
  const v = params[key];
  return typeof v === "string" ? v : undefined;
}

/** /hotel/facilities/[id]/qr - the facility's registration QR code. */
export async function QrPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  await requireUser("hotel", `/hotel/facilities/${id}/qr`);
  const [workplace, link, history] = await Promise.all([getWorkplace(id), getQrLink(id), getQrHistory(id)]);
  const manager = workplace.manager ?? false;
  return (
    <div className="space-y-6">
      <div>
        <PageHeader title="Registration QR code" description={`${workplace.name} · ${workplace.facilityCode}`} />
        <FacilityTabs id={id} current="qr" />
      </div>
      {!workplace.operational && (
        <Alert tone="info" title="Not open for online registration yet">
          You can prepare the QR code now; guests can use it once the facility is active.
        </Alert>
      )}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <Card title="QR code for guests" className="lg:col-span-2">
          {link ? (
            <div className="flex flex-col items-start gap-6 sm:flex-row">
              <div className="w-56 shrink-0 rounded-md border border-slate-200 bg-white p-2" role="img"
                aria-label={`QR code opening guest registration at ${workplace.name}`}
                dangerouslySetInnerHTML={{ __html: link.svg }} />
              <div className="space-y-3 text-sm text-slate-700">
                <p>Print this code and display it at reception or in rooms. Scanning it opens the registration page for
                  this facility only; it gives no access to guest or facility records.</p>
                <p className="break-all rounded bg-slate-100 p-2 font-mono text-xs">{link.url}</p>
                <p className="text-xs text-slate-500">Created {formatDateTime(link.createdAt)}</p>
              </div>
            </div>
          ) : (
            <EmptyState title="No active QR code">
              {manager ? "Create one to let guests enter their details on their phone." : "Ask your facility manager to create one."}
            </EmptyState>
          )}
        </Card>
        <Card title={manager ? "Manage (manager)" : "About"}>
          {manager ? (
            <div className="space-y-6">
              <GenerateQrButton facilityId={id} replacing={!!link} />
              {link && <div className="border-t border-slate-200 pt-4"><RevokeQrForm facilityId={id} /></div>}
            </div>
          ) : (
            <p className="text-sm text-slate-600">Only the facility manager can create, replace or revoke the QR code.</p>
          )}
        </Card>
      </div>
      {history.length > 0 && (
        <Card title="QR code history">
          <Table caption="QR codes of this facility" head={["Created", "Status", "Revoked", "Reason"]}>
            {history.map((h) => (
              <tr key={h.id}>
                <Td>{formatDateTime(h.createdAt)}</Td>
                <Td><StatusBadge status={h.status} /></Td>
                <Td>{formatDateTime(h.revokedAt)}</Td>
                <Td>{h.revokeReason ?? "—"}</Td>
              </tr>
            ))}
          </Table>
        </Card>
      )}
    </div>
  );
}

/** /hotel/facilities/[id]/arrivals - details guests submitted by QR. */
export async function ArrivalsPage({ params, searchParams }: { params: Promise<{ id: string }>; searchParams: SearchParams }) {
  const { id } = await params;
  await requireUser("hotel", `/hotel/facilities/${id}/arrivals`);
  const q = await searchParams;
  const requested = one(q, "status");
  const status: QueueStatus = QUEUE_STATUSES.includes(requested as QueueStatus) ? requested as QueueStatus : "PENDING";
  const page = Math.max(0, Number.parseInt(one(q, "page") ?? "0", 10) || 0);
  const [workplace, queue] = await Promise.all([getWorkplace(id), getQueue(id, status, page)]);
  const base = `/hotel/facilities/${id}/arrivals`;
  const items = queue.items ?? [];
  return (
    <>
      <PageHeader title="Online arrivals" description={`${workplace.name} · ${workplace.facilityCode}`} />
      <FacilityTabs id={id} current="arrivals" />
      {one(q, "done") === "rejected" && <div className="mb-4"><Alert tone="success">Submission rejected; the guest’s details were deleted.</Alert></div>}
      <p className="mb-4 text-sm text-slate-600">
        Guests who scanned the QR code wait here. Ask for their reference, check the details against the physical
        document, then register them. Unprocessed submissions are deleted automatically when they expire.
      </p>
      <nav aria-label="Filter arrivals" className="mb-4 flex flex-wrap gap-2">
        {QUEUE_STATUSES.map((s) => (
          <LinkButton key={s} href={`${base}?status=${s}`} variant={s === status ? "primary" : "secondary"}
            aria-current={s === status ? "true" : undefined}>{humanize(s === "PENDING" ? "WAITING" : s)}</LinkButton>
        ))}
      </nav>
      {items.length === 0 ? (
        <EmptyState title={status === "PENDING" ? "Nobody is waiting" : "Nothing to show"} />
      ) : (
        <>
          <Table caption="Online arrivals" head={["Reference", "Guest", "Document", "Submitted", status === "PENDING" ? "Expires" : "Outcome"]}>
            {items.map((r) => (
              <tr key={r.id}>
                <Td>
                  {r.status === "PENDING"
                    ? <Link href={`${base}/${r.id}`} className="font-mono font-medium text-navy-700 hover:underline">{r.reference}</Link>
                    : <span className="font-mono">{r.reference}</span>}
                </Td>
                <Td>{r.details ? `${r.details.surname}${r.details.givenNames ? `, ${r.details.givenNames}` : ""}` : <span className="text-slate-500">Details deleted</span>}</Td>
                <Td>{documentLabel(r.documentType)}{r.details && <> · {r.details.issuingCountry}</>}</Td>
                <Td>{formatDateTime(r.submittedAt)}</Td>
                <Td>{r.status === "PENDING" ? formatDateTime(r.expiresAt) : (
                  <><StatusBadge status={r.status} />{r.decisionReason && <span className="block text-xs text-slate-500">{r.decisionReason}</span>}
                    {r.guestId && <Link className="block text-xs text-navy-700 underline" href={`/hotel/facilities/${id}/guests/${r.guestId}`}>Guest record</Link>}</>
                )}</Td>
              </tr>
            ))}
          </Table>
          <Pagination page={queue.page ?? 0} totalPages={queue.totalPages ?? 1} totalItems={queue.totalItems ?? 0}
            hrefFor={(p) => `${base}?status=${status}&page=${p}`} />
        </>
      )}
    </>
  );
}

/** /hotel/facilities/[id]/arrivals/[arrivalId] - check and register, or reject. */
export async function ArrivalPage({ params }: { params: Promise<{ id: string; arrivalId: string }> }) {
  const { id, arrivalId } = await params;
  await requireUser("hotel", `/hotel/facilities/${id}/arrivals/${arrivalId}`);
  const [workplace, item, countries] = await Promise.all([getWorkplace(id), getArrival(id, arrivalId), getCountries()]);
  const d = item.details;
  return (
    <div className="space-y-6">
      <PageHeader title={`Online arrival ${item.reference}`} description={`${workplace.name} · ${workplace.facilityCode}`}
        actions={<LinkButton variant="ghost" href={`/hotel/facilities/${id}/arrivals`}>All arrivals</LinkButton>} />
      {!d ? (
        <Alert tone="info" title={`This submission is ${humanize(item.status).toLowerCase()}`}>
          Its details are no longer stored.{item.guestId && <> <Link className="underline" href={`/hotel/facilities/${id}/guests/${item.guestId}`}>Open the guest record</Link>.</>}
        </Alert>
      ) : (
        <>
          <Card title="Submitted">
            <DescriptionList items={[
              { label: "Reference", value: <span className="font-mono">{item.reference}</span> },
              { label: "Submitted", value: formatDateTime(item.submittedAt) },
              { label: "Expires", value: formatDateTime(item.expiresAt) },
              { label: "Document", value: documentLabel(d.documentType) },
              { label: "Date of birth", value: formatDate(d.dateOfBirth) },
            ]} />
          </Card>
          <Alert tone="warning" title="Check the physical document">
            Online details are typed by the guest and are not verified. Compare every field with the document and correct it before registering.
          </Alert>
          <Card title="Register the guest">
            <AcceptArrivalForm facilityId={id} id={arrivalId} version={item.version ?? 0} countries={countries} today={kigaliToday()}
              submitted={{ ...d, givenNames: d.givenNames ?? undefined, phone: d.phone ?? undefined, email: d.email ?? undefined }} />
          </Card>
          <Card title="Reject">
            <p className="mb-3 text-sm text-slate-600">For example when the guest does not arrive or the document does not match.</p>
            <RejectArrivalForm facilityId={id} id={arrivalId} version={item.version ?? 0} />
          </Card>
        </>
      )}
    </div>
  );
}
