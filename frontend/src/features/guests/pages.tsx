import Link from "next/link";
import { Button, LinkButton } from "@/components/ui/Button";
import { TextField } from "@/components/ui/Field";
import { Alert, EmptyState, SyntheticDataNotice } from "@/components/ui/Feedback";
import { Card, DescriptionList, PageHeader } from "@/components/ui/Layout";
import { Pagination, Table, Td } from "@/components/ui/Table";
import { StatusBadge } from "@/components/ui/Badge";
import { formatDate, formatDateTime, humanize } from "@/lib/format";
import { requireUser } from "@/server/auth";
import {
  DOCUMENT_TYPES, documentLabel, getCountries, getGuest, getVerifications, getWorkplace, getWorkplaces,
  searchGuestsWithinLimit,
} from "./data";
import { ContactForm, CorrectIdentityForm, RegisterGuestForm, ReverifyButton } from "./GuestForms";

type SearchParams = Promise<Record<string, string | string[] | undefined>>;

function one(params: Record<string, string | string[] | undefined>, key: string): string | undefined {
  const value = params[key];
  return typeof value === "string" ? value : undefined;
}

/** /hotel/guests - choose the facility you are working at. */
export async function GuestWorkplacesPage() {
  await requireUser("hotel", "/hotel/guests");
  const workplaces = await getWorkplaces();
  return (
    <>
      <PageHeader title="Guests" description="Choose the facility you are working at." />
      {workplaces.length === 0 ? (
        <EmptyState title="You are not assigned to any facility">
          Ask your facility manager to add you as staff.
        </EmptyState>
      ) : (
        <ul className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          {workplaces.map((w) => (
            <li key={w.facilityId}>
              <Link href={`/hotel/facilities/${w.facilityId}/guests`}
                className="block rounded-lg border border-slate-200 bg-white p-4 hover:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-100">
                <span className="flex items-center justify-between gap-2">
                  <span className="font-medium text-navy-900">{w.name}</span>
                  <StatusBadge status={w.status} />
                </span>
                <span className="block font-mono text-xs text-slate-500">{w.facilityCode}</span>
                {!w.operational && (
                  <span className="mt-2 block text-xs text-slate-600">Guest registration opens when the facility is active.</span>
                )}
              </Link>
            </li>
          ))}
        </ul>
      )}
    </>
  );
}

/** /hotel/facilities/[id]/guests - guests registered at the facility. */
export async function GuestListPage({ params, searchParams }: { params: Promise<{ id: string }>; searchParams: SearchParams }) {
  const { id } = await params;
  await requireUser("hotel", `/hotel/facilities/${id}/guests`);
  const q = await searchParams;
  const name = one(q, "name")?.trim().slice(0, 100) || undefined;
  const page = Math.max(0, Number.parseInt(one(q, "page") ?? "0", 10) || 0);
  const [workplace, search] = await Promise.all([getWorkplace(id), searchGuestsWithinLimit(id, name, page)]);
  const base = `/hotel/facilities/${id}/guests`;
  const guests = search.page;
  const items = guests?.items ?? [];
  const hrefFor = (p: number) => `${base}?${new URLSearchParams({ ...(name ? { name } : {}), page: String(p) })}`;

  return (
    <>
      <PageHeader
        title="Guests"
        description={`${workplace.name} · ${workplace.facilityCode}`}
        actions={workplace.operational
          ? <LinkButton href={`${base}/new`}>Register a guest</LinkButton>
          : <StatusBadge status={workplace.status} />}
      />
      {!workplace.operational && (
        <Alert tone="info" title="Guest registration is closed">
          Guests can be registered only while the facility is active.
        </Alert>
      )}
      <form method="get" className="mb-4 mt-4 flex flex-col gap-3 sm:flex-row sm:items-end">
        <div className="sm:w-80">
          <TextField label="Name" name="name" defaultValue={name} maxLength={100} placeholder="Surname or given name" />
        </div>
        <Button type="submit" variant="secondary">Search</Button>
        {name && <LinkButton href={base} variant="ghost">Clear</LinkButton>}
      </form>
      {search.limited ? (
        <Alert tone="warning" title="Search paused">{search.limited}</Alert>
      ) : items.length === 0 ? (
        <EmptyState title={name ? "No guests match this name" : "No guests registered here yet"} />
      ) : (
        <>
          <Table caption="Guests registered at this facility" head={["Guest", "Document", "Date of birth", "Identity"]}>
            {items.map((g) => (
              <tr key={g.id}>
                <Td>
                  <Link href={`${base}/${g.id}`} className="font-medium text-navy-700 hover:underline">
                    {g.surname}{g.givenNames ? `, ${g.givenNames}` : ""}
                  </Link>
                </Td>
                <Td>{documentLabel(g.documentType)} · {g.issuingCountry}<span className="block font-mono text-xs text-slate-500">{g.documentNumberMasked}</span></Td>
                <Td>{formatDate(g.dateOfBirth)}</Td>
                <Td>
                  <StatusBadge status={g.verificationStatus} />
                  {g.syntheticVerification && <span className="ml-1 text-xs text-amber-800">(synthetic)</span>}
                </Td>
              </tr>
            ))}
          </Table>
          <Pagination page={guests?.page ?? 0} totalPages={guests?.totalPages ?? 1} totalItems={guests?.totalItems ?? 0} hrefFor={hrefFor} />
        </>
      )}
    </>
  );
}

/** /hotel/facilities/[id]/guests/new */
export async function NewGuestPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  await requireUser("hotel", `/hotel/facilities/${id}/guests/new`);
  const [workplace, countries] = await Promise.all([getWorkplace(id), getCountries()]);
  return (
    <>
      <PageHeader title="Register a guest" description={`${workplace.name} · ${workplace.facilityCode}`}
        actions={<LinkButton variant="ghost" href={`/hotel/facilities/${id}/guests`}>Back to guests</LinkButton>} />
      {workplace.operational ? (
        <Card>
          <p className="mb-4 text-sm text-slate-600">
            Check the original document and enter the details exactly as printed. If this document was already
            registered at any facility, the existing record is reused when the details match.
          </p>
          <RegisterGuestForm facilityId={id} countries={countries} documentTypes={DOCUMENT_TYPES} />
        </Card>
      ) : (
        <Alert tone="warning" title="Guest registration is closed">Guests can be registered only while the facility is active.</Alert>
      )}
    </>
  );
}

const ATTEMPT_MESSAGES: Record<string, string> = {
  VERIFIED: "The identity was confirmed.",
  MISMATCH: "The identity service holds different details for this document. Check the document and correct any typing errors below.",
  NOT_FOUND: "The identity service has no record of this document. Check the document number with the guest.",
  UNAVAILABLE: "The identity service is unavailable; the guest is registered as unverified. Try verifying again later.",
  NOT_SUPPORTED: "No identity service exists for this document type; the guest is registered as unverified.",
};

/** /hotel/facilities/[id]/guests/[guestId] */
export async function GuestDetailPage({ params, searchParams }: {
  params: Promise<{ id: string; guestId: string }>; searchParams: SearchParams;
}) {
  const { id, guestId } = await params;
  await requireUser("hotel", `/hotel/facilities/${id}/guests/${guestId}`);
  const q = await searchParams;
  const [guest, history, countries] = await Promise.all([getGuest(id, guestId), getVerifications(id, guestId), getCountries()]);
  const verification = guest.verification;
  const verified = verification?.status === "VERIFIED";
  const registered = one(q, "registered");
  const attempt = one(q, "attempt");

  return (
    <div className="space-y-6">
      <PageHeader
        title={`${guest.surname}${guest.givenNames ? `, ${guest.givenNames}` : ""}`}
        description={`${documentLabel(guest.documentType)} · ${guest.issuingCountryName} · ${guest.documentNumberMasked}`}
        actions={<>
          <LinkButton href={`/hotel/facilities/${id}/stays/new?guestId=${guestId}`}>Check in</LinkButton>
          <LinkButton variant="ghost" href={`/hotel/facilities/${id}/guests`}>All guests</LinkButton>
        </>}
      />
      {registered && (
        <Alert tone={attempt && attempt !== "VERIFIED" ? "warning" : "success"}
          title={registered === "LINKED_EXISTING" ? "Existing guest record linked to this facility" : "Guest registered"}>
          {attempt ? ATTEMPT_MESSAGES[attempt] : "The identity was verified previously."}
        </Alert>
      )}

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <Card title="Identity" className="lg:col-span-2">
          <DescriptionList items={[
            { label: "Document", value: `${documentLabel(guest.documentType)}, issued by ${guest.issuingCountryName}` },
            { label: "Document number", value: <span className="font-mono">{guest.documentNumberMasked}</span> },
            { label: "Surname", value: guest.surname },
            { label: "Given names", value: guest.givenNames || "—" },
            { label: "Date of birth", value: formatDate(guest.dateOfBirth) },
            { label: "Sex", value: humanize(guest.sex) },
            { label: "Nationality", value: guest.nationalityName },
            { label: "First registered here", value: formatDateTime(guest.firstRegisteredHereAt) },
          ]} />
        </Card>
        <Card title="Identity verification">
          <div className="space-y-3">
            <StatusBadge status={verification?.status} />
            <p className="text-sm text-slate-700">{verification?.notice}</p>
            {verification?.verifiedAt && <p className="text-xs text-slate-600">Verified {formatDateTime(verification.verifiedAt)}</p>}
            {verification?.syntheticData && verification.source && <SyntheticDataNotice source={verification.source} />}
            {!verified && <ReverifyButton facilityId={id} guestId={guestId} />}
          </div>
        </Card>
      </div>

      {!verified && (
        <Card title="Correct personal details">
          <p className="mb-4 text-sm text-slate-600">
            Use this to fix typing errors. The document type, country and number identify the record and cannot be
            changed here. Corrections are audited and verified again.
          </p>
          <CorrectIdentityForm facilityId={id} guestId={guestId} version={guest.version ?? 0} countries={countries}
            defaults={{
              surname: guest.surname, givenNames: guest.givenNames, dateOfBirth: guest.dateOfBirth,
              sex: guest.sex, nationality: guest.nationality,
            }} />
        </Card>
      )}

      <Card title="Contact details">
        <ContactForm facilityId={id} guestId={guestId} version={guest.version ?? 0}
          defaults={{ phone: guest.phone ?? undefined, email: guest.email ?? undefined }} />
      </Card>

      <Card title="Verification history">
        {history.length === 0 ? <EmptyState title="No verification attempts" /> : (
          <Table caption="Verification attempts" head={["When", "Service", "Outcome", "Source"]}>
            {history.map((h) => (
              <tr key={h.id}>
                <Td>{formatDateTime(h.requestedAt)}</Td>
                <Td>{h.provider}</Td>
                <Td>{humanize(h.outcome)}</Td>
                <Td><span className="font-mono text-xs">{h.source}</span>{h.syntheticData && <span className="ml-1 text-xs text-amber-800">(synthetic)</span>}</Td>
              </tr>
            ))}
          </Table>
        )}
      </Card>
    </div>
  );
}
