import Link from "next/link";
import { Button, LinkButton } from "@/components/ui/Button";
import { TextField } from "@/components/ui/Field";
import { Alert, EmptyState } from "@/components/ui/Feedback";
import { Card, DescriptionList, PageHeader, StatTile } from "@/components/ui/Layout";
import { Pagination, Table, Td } from "@/components/ui/Table";
import { StatusBadge } from "@/components/ui/Badge";
import { formatDate, formatDateTime } from "@/lib/format";
import { requireUser } from "@/server/auth";
import { documentLabel, getGuest, getWorkplace, getWorkplaces, searchGuestsWithinLimit } from "@/features/guests/data";
import {
  getOccupancy, getRoomCategories, getRooms, getStay, listStays, purposeLabel, STAY_PURPOSES, STAY_STATUSES,
  type RoomView, type StayStatus,
} from "./data";
import {
  CheckInForm, CheckOutForm, CorrectTimesForm, ExtendStayForm, RoomCategoryEditForm, RoomCategoryForm, RoomChangeForm,
  RoomForm, RoomStatusForm, VoidStayForm,
} from "./HotelOpsForms";
import { addDays, kigaliNowLocal, kigaliToday } from "./time";
import { FacilityTabs } from "./FacilityTabs";
import { getPendingCount } from "@/features/selfreg/staff";

type SearchParams = Promise<Record<string, string | string[] | undefined>>;
type IdParams = Promise<{ id: string }>;

function one(params: Record<string, string | string[] | undefined>, key: string): string | undefined {
  const value = params[key];
  return typeof value === "string" ? value : undefined;
}

function pageOf(params: Record<string, string | string[] | undefined>): number {
  return Math.max(0, Number.parseInt(one(params, "page") ?? "0", 10) || 0);
}

function roomOptions(rooms: RoomView[], excludeRoomId?: string) {
  return rooms.filter((r) => r.hasSpace && r.id !== excludeRoomId);
}

/** /hotel/front-desk - choose the facility you are working at. */
export async function FrontDeskWorkplacesPage() {
  await requireUser("hotel", "/hotel/front-desk");
  const workplaces = await getWorkplaces();
  return (
    <>
      <PageHeader title="Front desk" description="Choose the facility you are working at." />
      {workplaces.length === 0 ? (
        <EmptyState title="You are not assigned to any facility">Ask your facility manager to add you as staff.</EmptyState>
      ) : (
        <ul className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          {workplaces.map((w) => (
            <li key={w.facilityId}>
              <Link href={`/hotel/facilities/${w.facilityId}/stays`}
                className="block rounded-lg border border-slate-200 bg-white p-4 hover:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-100">
                <span className="flex items-center justify-between gap-2">
                  <span className="font-medium text-navy-900">{w.name}</span>
                  <StatusBadge status={w.status} />
                </span>
                <span className="block font-mono text-xs text-slate-500">{w.facilityCode}</span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </>
  );
}

/** /hotel/facilities/[id]/stays - occupancy and stays. */
export async function StaysPage({ params, searchParams }: { params: IdParams; searchParams: SearchParams }) {
  const { id } = await params;
  await requireUser("hotel", `/hotel/facilities/${id}/stays`);
  const q = await searchParams;
  const requested = one(q, "status");
  const status: StayStatus | undefined = requested === "ALL" ? undefined
    : STAY_STATUSES.includes(requested as StayStatus) ? requested as StayStatus : "IN_HOUSE";
  const page = pageOf(q);
  const [workplace, occupancy, stays, waiting] = await Promise.all([
    getWorkplace(id), getOccupancy(id), listStays(id, { status }, page), getPendingCount(id),
  ]);
  const base = `/hotel/facilities/${id}/stays`;
  const items = stays.items ?? [];
  const statusParam = status ?? "ALL";
  const filters: { value: string; label: string }[] = [
    { value: "IN_HOUSE", label: "In house" }, { value: "CHECKED_OUT", label: "Checked out" },
    { value: "VOIDED", label: "Voided" }, { value: "ALL", label: "All" },
  ];

  return (
    <>
      <PageHeader title="Front desk" description={`${workplace.name} · ${workplace.facilityCode}`}
        actions={workplace.operational ? <LinkButton href={`${base}/new`}>Check in a guest</LinkButton> : undefined} />
      <FacilityTabs id={id} current="stays" />
      {!workplace.operational && (
        <Alert tone="info" title="Check-in is closed">Guests can be checked in only while the facility is active.</Alert>
      )}
      <div className="mb-6 mt-4 grid grid-cols-2 gap-4 lg:grid-cols-4">
        <StatTile label="Guests in house" value={occupancy.guestsInHouse ?? 0} />
        <StatTile label="Rooms occupied" value={`${occupancy.roomsOccupied ?? 0} / ${occupancy.roomsInService ?? 0}`}
          note="Of rooms in service" />
        <StatTile label="Overdue departures" value={occupancy.overdue ?? 0} note="Past expected check-out" />
        <Link href={`/hotel/facilities/${id}/arrivals`} className="rounded-lg focus:outline-none focus:ring-2 focus:ring-brand-100">
          <StatTile label="Online arrivals waiting" value={waiting} note="Submitted by QR, not yet checked" />
        </Link>
      </div>
      <nav aria-label="Filter stays" className="mb-4 flex flex-wrap gap-2">
        {filters.map((f) => (
          <LinkButton key={f.value} href={`${base}?status=${f.value}`} variant={f.value === statusParam ? "primary" : "secondary"}
            aria-current={f.value === statusParam ? "true" : undefined}>{f.label}</LinkButton>
        ))}
      </nav>
      {items.length === 0 ? (
        <EmptyState title={status === "IN_HOUSE" ? "No guests in house" : "No stays to show"} />
      ) : (
        <>
          <Table caption="Stays" head={["Guest", "Room", "Checked in", "Expected out", "Nights", "Status"]}>
            {items.map((s) => (
              <tr key={s.id}>
                <Td>
                  <Link href={`${base}/${s.id}`} className="font-medium text-navy-700 hover:underline">{s.guest?.displayName}</Link>
                  <span className="block font-mono text-xs text-slate-500">{s.guest?.documentNumberMasked}</span>
                </Td>
                <Td>{s.currentRoom?.roomNumber ?? "—"}</Td>
                <Td>{formatDateTime(s.checkedInAt)}{s.lateEntry && <span className="ml-1 text-xs text-amber-800">(late entry)</span>}</Td>
                <Td>{formatDate(s.expectedCheckOutDate)}{s.overdue && <span className="ml-1 text-xs font-medium text-red-700">overdue</span>}</Td>
                <Td className="tabular-nums">{s.roomNights}</Td>
                <Td><StatusBadge status={s.status} /></Td>
              </tr>
            ))}
          </Table>
          <Pagination page={stays.page ?? 0} totalPages={stays.totalPages ?? 1} totalItems={stays.totalItems ?? 0}
            hrefFor={(p) => `${base}?status=${statusParam}&page=${p}`} />
        </>
      )}
    </>
  );
}

/** /hotel/facilities/[id]/stays/new[?guestId=] - choose a registered guest, then a room. */
export async function CheckInPage({ params, searchParams }: { params: IdParams; searchParams: SearchParams }) {
  const { id } = await params;
  await requireUser("hotel", `/hotel/facilities/${id}/stays/new`);
  const q = await searchParams;
  const guestId = one(q, "guestId");
  const workplace = await getWorkplace(id);
  const base = `/hotel/facilities/${id}`;
  const header = (
    <PageHeader title="Check in a guest" description={`${workplace.name} · ${workplace.facilityCode}`}
      actions={<LinkButton variant="ghost" href={`${base}/stays`}>Back to front desk</LinkButton>} />
  );
  if (!workplace.operational) {
    return <>{header}<Alert tone="warning" title="Check-in is closed">Guests can be checked in only while the facility is active.</Alert></>;
  }

  if (!guestId) {
    const name = one(q, "name")?.trim().slice(0, 100) || undefined;
    const search = name ? await searchGuestsWithinLimit(id, name, 0) : undefined;
    const guests = search?.page;
    return (
      <>
        {header}
        <Card title="1. Find the guest">
          <p className="mb-4 text-sm text-slate-600">
            Only guests registered at this facility can be checked in. New guest?{" "}
            <Link className="font-medium text-navy-700 underline" href={`${base}/guests/new`}>Register them first</Link>.
          </p>
          <form method="get" className="flex flex-col gap-3 sm:flex-row sm:items-end">
            <div className="sm:w-80"><TextField label="Guest name" name="name" defaultValue={name} required maxLength={100} /></div>
            <Button type="submit" variant="secondary">Search</Button>
          </form>
          {search?.limited && <div className="mt-4"><Alert tone="warning" title="Search paused">{search.limited}</Alert></div>}
          {guests && ((guests.items ?? []).length === 0 ? (
            <div className="mt-4"><EmptyState title="No registered guest matches this name" /></div>
          ) : (
            <ul className="mt-4 divide-y divide-slate-200 rounded-md border border-slate-200">
              {(guests.items ?? []).map((g) => (
                <li key={g.id} className="flex items-center justify-between gap-3 px-4 py-3">
                  <span>
                    <span className="font-medium text-navy-900">{g.surname}{g.givenNames ? `, ${g.givenNames}` : ""}</span>
                    <span className="block text-xs text-slate-500">{documentLabel(g.documentType)} · {g.issuingCountry} · <span className="font-mono">{g.documentNumberMasked}</span></span>
                  </span>
                  <LinkButton variant="secondary" href={`${base}/stays/new?guestId=${g.id}`}>Select</LinkButton>
                </li>
              ))}
            </ul>
          ))}
        </Card>
      </>
    );
  }

  const [guest, rooms, inHouse] = await Promise.all([
    getGuest(id, guestId), getRooms(id), listStays(id, { status: "IN_HOUSE", guestId }, 0, 1),
  ]);
  const current = inHouse.items?.[0];
  const available = roomOptions(rooms);
  const today = kigaliToday();
  return (
    <>
      {header}
      <Card title="Guest" className="mb-6">
        <DescriptionList items={[
          { label: "Name", value: `${guest.surname}${guest.givenNames ? `, ${guest.givenNames}` : ""}` },
          { label: "Document", value: <>{documentLabel(guest.documentType)} · {guest.issuingCountryName} · <span className="font-mono">{guest.documentNumberMasked}</span></> },
          { label: "Identity", value: <StatusBadge status={guest.verification?.status} /> },
          { label: "Nationality", value: guest.nationalityName },
        ]} />
        <p className="mt-3 text-sm"><Link className="text-navy-700 underline" href={`${base}/stays/new`}>Choose a different guest</Link></p>
      </Card>
      {guest.verification?.status !== "VERIFIED" && (
        <div className="mb-6">
          <Alert tone="warning" title="Identity not verified">
            Check the original document carefully. You can still check the guest in; the stay shows the identity as unverified.
          </Alert>
        </div>
      )}
      {current ? (
        <Alert tone="info" title="This guest is already in house">
          <Link className="underline" href={`${base}/stays/${current.id}`}>Open the current stay</Link> to change room or check out.
        </Alert>
      ) : available.length === 0 ? (
        <Alert tone="warning" title="No room has space">
          All rooms in service are full. Check a guest out or <Link className="underline" href={`${base}/rooms`}>review rooms</Link>.
        </Alert>
      ) : (
        <Card title="2. Room and stay">
          <CheckInForm facilityId={id} guestId={guestId} rooms={available} purposes={STAY_PURPOSES} today={today}
            defaultCheckOut={addDays(today, 1)} nowLocal={kigaliNowLocal()} />
        </Card>
      )}
    </>
  );
}

const DONE: Record<string, string> = {
  "checked-in": "Guest checked in.",
  "checked-out": "Guest checked out.",
  voided: "Stay voided. The record is kept for audit.",
};

/** /hotel/facilities/[id]/stays/[stayId] */
export async function StayDetailPage({ params, searchParams }: {
  params: Promise<{ id: string; stayId: string }>; searchParams: SearchParams;
}) {
  const { id, stayId } = await params;
  await requireUser("hotel", `/hotel/facilities/${id}/stays/${stayId}`);
  const q = await searchParams;
  const [workplace, detail, rooms] = await Promise.all([getWorkplace(id), getStay(id, stayId), getRooms(id)]);
  const stay = detail.stay ?? {};
  const history = detail.rooms ?? [];
  const corrections = detail.corrections ?? [];
  const inHouse = stay.status === "IN_HOUSE";
  const done = one(q, "done");
  const version = stay.version ?? 0;
  const today = kigaliToday();
  const others = roomOptions(rooms, stay.currentRoom?.id);

  return (
    <div className="space-y-6">
      <PageHeader title={stay.guest?.displayName ?? "Stay"}
        description={`${workplace.name} · ${workplace.facilityCode}`}
        actions={<>
          {stay.guest?.id && <LinkButton variant="ghost" href={`/hotel/facilities/${id}/guests/${stay.guest.id}`}>Guest record</LinkButton>}
          <LinkButton variant="ghost" href={`/hotel/facilities/${id}/stays`}>Front desk</LinkButton>
        </>} />
      {done && DONE[done] && <Alert tone="success">{DONE[done]}</Alert>}
      {stay.overdue && <Alert tone="warning" title="Past expected check-out">Check the guest out or update the expected date.</Alert>}

      <Card title="Stay">
        <DescriptionList items={[
          { label: "Status", value: <StatusBadge status={stay.status} /> },
          { label: "Room", value: stay.currentRoom?.roomNumber ?? "—" },
          { label: "Guest document", value: <>{documentLabel(stay.guest?.documentType)} · {stay.guest?.issuingCountry} · <span className="font-mono">{stay.guest?.documentNumberMasked}</span></> },
          { label: "Identity", value: <StatusBadge status={stay.guest?.verificationStatus} /> },
          { label: "Checked in", value: <>{formatDateTime(stay.checkedInAt)}{stay.lateEntry && <span className="ml-1 text-xs text-amber-800">(late entry)</span>}</> },
          { label: "Expected check-out", value: formatDate(stay.expectedCheckOutDate) },
          { label: "Checked out", value: formatDateTime(stay.checkedOutAt) },
          { label: inHouse ? "Nights so far" : "Room nights", value: stay.roomNights },
          { label: "Purpose", value: purposeLabel(stay.purpose) },
          ...(stay.status === "VOIDED" ? [
            { label: "Voided", value: formatDateTime(stay.voidedAt) },
            { label: "Void reason", value: stay.voidReason },
          ] : []),
        ]} />
      </Card>

      {inHouse && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
          <Card title="Check out">
            <CheckOutForm facilityId={id} stayId={stayId} version={version} nowLocal={kigaliNowLocal()} />
          </Card>
          <Card title="Change room">
            {others.length === 0
              ? <p className="text-sm text-slate-600">No other room has space.</p>
              : <RoomChangeForm facilityId={id} stayId={stayId} version={version} rooms={others} />}
          </Card>
          <Card title="Extend or shorten">
            <ExtendStayForm facilityId={id} stayId={stayId} version={version}
              current={stay.expectedCheckOutDate ?? today} today={today} />
          </Card>
        </div>
      )}

      <Card title="Room history">
        <Table caption="Rooms during this stay" head={["Room", "From", "Until", "Reason"]}>
          {history.map((a) => (
            <tr key={a.id}>
              <Td>{a.room?.roomNumber}{a.voided && <span className="ml-1 text-xs text-slate-500">(void)</span>}</Td>
              <Td>{formatDateTime(a.startedAt)}</Td>
              <Td>{a.endedAt ? formatDateTime(a.endedAt) : inHouse ? "Now" : "—"}</Td>
              <Td>{a.changeReason ?? "—"}</Td>
            </tr>
          ))}
        </Table>
      </Card>

      {corrections.length > 0 && (
        <Card title="Corrections">
          <Table caption="Corrections of recorded times" head={["Corrected", "Check-in", "Check-out", "Reason"]}>
            {corrections.map((c) => (
              <tr key={c.id}>
                <Td>{formatDateTime(c.correctedAt)}</Td>
                <Td>{formatDateTime(c.previousCheckedInAt)} → {formatDateTime(c.checkedInAt)}</Td>
                <Td>{c.checkedOutAt ? `${formatDateTime(c.previousCheckedOutAt)} → ${formatDateTime(c.checkedOutAt)}` : "—"}</Td>
                <Td>{c.reason}</Td>
              </tr>
            ))}
          </Table>
        </Card>
      )}

      {stay.status !== "VOIDED" && workplace.manager && (
        <Card title="Correct recorded times (manager)">
          <p className="mb-4 text-sm text-slate-600">
            For times entered wrongly, within 72 hours. Room changes stay where they are, so the times must still
            enclose them. The previous times and your reason are kept.
          </p>
          <CorrectTimesForm facilityId={id} stayId={stayId} version={version} checkedInAt={stay.checkedInAt}
            checkedOutAt={stay.checkedOutAt} nowLocal={kigaliNowLocal()} />
        </Card>
      )}

      {stay.status !== "VOIDED" && workplace.manager && (
        <Card title="Void (manager)">
          <p className="mb-4 text-sm text-slate-600">Only for a check-in recorded in error, such as the wrong guest.</p>
          <VoidStayForm facilityId={id} stayId={stayId} version={version} />
        </Card>
      )}
    </div>
  );
}

/** /hotel/facilities/[id]/rooms - room inventory; managers change it. */
export async function RoomsPage({ params }: { params: IdParams }) {
  const { id } = await params;
  await requireUser("hotel", `/hotel/facilities/${id}/rooms`);
  const [workplace, categories, rooms] = await Promise.all([getWorkplace(id), getRoomCategories(id), getRooms(id)]);
  const inUse = rooms.filter((r) => r.status !== "RETIRED").length;
  const declared = workplace.declaredRoomCount ?? 0;
  const manager = workplace.manager ?? false;

  return (
    <div className="space-y-6">
      <div>
        <PageHeader title="Rooms" description={`${workplace.name} · ${workplace.facilityCode}`} />
        <FacilityTabs id={id} current="rooms" />
      </div>
      <p className="text-sm text-slate-700">
        <span className="font-medium tabular-nums">{inUse}</span> of <span className="font-medium tabular-nums">{declared}</span> declared
        rooms set up.{manager && inUse >= declared && " To add more, update the declared room count in the facility profile first."}
      </p>

      <Card title="Rooms">
        {rooms.length === 0 ? <EmptyState title="No rooms yet">{manager ? "Add a category, then rooms." : "Ask your manager to set up rooms."}</EmptyState> : (
          <Table caption="Rooms" head={manager ? ["Room", "Category", "Floor", "Occupancy", "Status", "Change status"]
            : ["Room", "Category", "Floor", "Occupancy", "Status"]}>
            {rooms.map((r) => (
              <tr key={r.id}>
                <Td className="font-medium">{r.roomNumber}</Td>
                <Td>{r.categoryName}</Td>
                <Td>{r.floor ?? "—"}</Td>
                <Td className="tabular-nums">{r.occupants} / {r.maxOccupancy}</Td>
                <Td><StatusBadge status={r.status} /></Td>
                {manager && (
                  <Td>
                    {r.status === "RETIRED" ? <span className="text-xs text-slate-500">Final</span> : (
                      <RoomStatusForm key={r.id} facilityId={id} roomId={r.id!} roomNumber={r.roomNumber!}
                        version={r.version ?? 0} current={r.status!} />
                    )}
                  </Td>
                )}
              </tr>
            ))}
          </Table>
        )}
      </Card>

      {manager && categories.length > 0 && inUse < declared && (
        <Card title="Add a room">
          <RoomForm facilityId={id} categories={categories.filter((c) => c.active).map((c) => ({
            value: c.id!, label: `${c.name} (${c.maxOccupancy} guests)`,
          }))} />
        </Card>
      )}

      <Card title="Room categories">
        {categories.length === 0 ? <EmptyState title="No categories yet" /> : (
          <Table caption="Room categories" head={["Name", "Guests per room", "Description", "Status"]}>
            {categories.map((c) => (
              <tr key={c.id}>
                <Td className="font-medium">{c.name}</Td>
                <Td className="tabular-nums">{c.maxOccupancy}</Td>
                <Td>{c.description ?? "—"}</Td>
                <Td>{c.active ? "Active" : "Inactive"}</Td>
              </tr>
            ))}
          </Table>
        )}
        {manager && categories.length > 0 && (
          <div className="mt-4 space-y-2">
            {categories.map((c) => (
              <details key={c.id} className="rounded-md border border-slate-200 p-3">
                <summary className="cursor-pointer text-sm font-medium text-navy-700">Edit {c.name}</summary>
                <div className="mt-3">
                  <RoomCategoryEditForm facilityId={id} category={{
                    id: c.id!, version: c.version ?? 0, name: c.name ?? "", description: c.description,
                    maxOccupancy: c.maxOccupancy ?? 1, active: c.active ?? true,
                  }} />
                </div>
              </details>
            ))}
          </div>
        )}
        {manager && <div className="mt-6 border-t border-slate-200 pt-4"><RoomCategoryForm facilityId={id} /></div>}
      </Card>
      {!manager && <p className="text-xs text-slate-500">Rooms are set up by the facility manager.</p>}
    </div>
  );
}
