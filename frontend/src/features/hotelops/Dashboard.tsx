import Link from "next/link";
import { StatusBadge } from "@/components/ui/Badge";
import { Cell, DashboardSection, DashboardTable, FigureStrip, plural, TaskList, type Task } from "@/components/ui/Dashboard";
import { EmptyState } from "@/components/ui/Feedback";
import { humanize } from "@/lib/format";
import { getWorkplaces } from "@/features/guests/data";
import { getCalendar } from "@/features/reporting/data";
import { getPendingCount } from "@/features/selfreg/staff";
import { getOccupancy, type OccupancyView } from "./data";
import { addDays, kigaliToday } from "./time";

type FacilityToday = {
  id: string;
  name: string;
  code: string;
  status: string;
  operational: boolean;
  occupancy?: OccupancyView;
  waiting?: number;
  lastReport?: string;
  unsubmitted: number;
};

/** Loads today's position for every facility the user works at. A failing facility does not break the page. */
async function loadToday(): Promise<FacilityToday[]> {
  const today = kigaliToday();
  const yesterday = addDays(today, -1);
  const workplaces = await getWorkplaces();
  return Promise.all(workplaces.map(async (w): Promise<FacilityToday> => {
    const id = w.facilityId!;
    const base: FacilityToday = {
      id, name: w.name ?? "—", code: w.facilityCode ?? "", status: w.status ?? "", operational: !!w.operational,
      unsubmitted: 0,
    };
    if (!w.operational) return base;
    const [occupancy, waiting, days] = await Promise.allSettled([
      getOccupancy(id), getPendingCount(id), getCalendar(id, addDays(today, -7), yesterday),
    ]);
    const calendar = days.status === "fulfilled" ? days.value : [];
    return {
      ...base,
      occupancy: occupancy.status === "fulfilled" ? occupancy.value : undefined,
      waiting: waiting.status === "fulfilled" ? waiting.value : undefined,
      lastReport: calendar.find((d) => d.date === yesterday)?.status,
      unsubmitted: calendar.filter((d) => d.status === "MISSING" || d.status === "DUE").length,
    };
  }));
}

function sum(list: FacilityToday[], pick: (f: FacilityToday) => number | undefined): number {
  return list.reduce((total, f) => total + (pick(f) ?? 0), 0);
}

function percent(part: number, whole: number): number | null {
  return whole > 0 ? Math.round((part / whole) * 100) : null;
}

export async function HotelDashboard() {
  const facilities = await loadToday();

  if (facilities.length === 0) {
    return (
      <EmptyState title="You are not assigned to any facility yet">
        Register your facility, or ask its manager to add you as staff.
      </EmptyState>
    );
  }

  const running = facilities.filter((f) => f.operational);
  const inHouse = sum(running, (f) => f.occupancy?.guestsInHouse);
  const occupied = sum(running, (f) => f.occupancy?.roomsOccupied);
  const inService = sum(running, (f) => f.occupancy?.roomsInService);
  const overdue = sum(running, (f) => f.occupancy?.overdue);
  const waiting = sum(running, (f) => f.waiting);
  const occupancyRate = percent(occupied, inService);

  const tasks: Task[] = facilities.flatMap((f) => {
    const items: Task[] = [];
    if (!f.operational) {
      items.push({ key: `${f.id}-status`, href: `/hotel/facilities/${f.id}`, action: "View facility",
        text: `${f.name} is ${humanize(f.status).toLowerCase()}. Guests cannot be checked in until it is active.` });
    }
    if (f.unsubmitted > 0) {
      items.push({ key: `${f.id}-reports`, href: `/hotel/facilities/${f.id}/reports`, action: "Review reports",
        text: `${f.name}: ${plural(f.unsubmitted, "daily report")} not submitted.` });
    }
    if ((f.waiting ?? 0) > 0) {
      items.push({ key: `${f.id}-arrivals`, href: `/hotel/facilities/${f.id}/arrivals`, action: "Open arrivals",
        text: `${f.name}: ${plural(f.waiting!, "online arrival")} waiting for reception.` });
    }
    if ((f.occupancy?.overdue ?? 0) > 0) {
      items.push({ key: `${f.id}-overdue`, href: `/hotel/facilities/${f.id}/stays`, action: "Open front desk",
        text: `${f.name}: ${plural(f.occupancy!.overdue!, "guest")} past expected check-out.` });
    }
    return items;
  });

  return (
    <div className="space-y-8">
      <FigureStrip label="Today across your facilities" items={[
        { label: "Guests in house", value: inHouse },
        { label: "Room occupancy", value: occupancyRate === null ? "—" : `${occupancyRate}%`,
          detail: inService > 0 ? `${occupied} of ${inService} rooms` : "No rooms in service" },
        { label: "Overdue departures", value: overdue, warn: overdue > 0, detail: "Past expected check-out" },
        { label: "Online arrivals", value: waiting, warn: waiting > 0, detail: "Waiting for reception" },
      ]} />

      <DashboardSection title="Needs attention">
        <TaskList tasks={tasks} empty="Nothing outstanding. Reports are up to date and no guests are waiting." />
      </DashboardSection>

      <DashboardSection title="Your facilities" link={{ href: "/hotel/facilities", label: "All facility records" }}>
        <DashboardTable caption="Today at each facility" minWidth={640} head={[
          { label: "Facility" }, { label: "Occupancy" }, { label: "In house", align: "right" },
          { label: "Yesterday’s report" }, { label: "Actions", hidden: true },
        ]}>
          {facilities.map((f) => (
            <tr key={f.id}>
              <Cell>
                <Link href={`/hotel/facilities/${f.id}`} className="font-medium text-ink-900 hover:underline">{f.name}</Link>
                <span className="mt-0.5 flex items-center gap-2 text-xs text-ink-500">
                  <span className="font-mono">{f.code}</span>
                  {!f.operational && <StatusBadge status={f.status} />}
                </span>
              </Cell>
              <Cell>
                {f.occupancy ? <OccupancyBar occupied={f.occupancy.roomsOccupied ?? 0} total={f.occupancy.roomsInService ?? 0} />
                  : <span className="text-ink-500">—</span>}
              </Cell>
              <Cell align="right">{f.occupancy?.guestsInHouse ?? "—"}</Cell>
              <Cell>{f.lastReport ? <StatusBadge status={f.lastReport} /> : <span className="text-ink-500">—</span>}</Cell>
              <Cell className="text-right">
                {f.operational && (
                  <Link href={`/hotel/facilities/${f.id}/stays`} className="font-medium text-brand-700 hover:underline">Front desk</Link>
                )}
              </Cell>
            </tr>
          ))}
        </DashboardTable>
      </DashboardSection>
    </div>
  );
}

function OccupancyBar({ occupied, total }: { occupied: number; total: number }) {
  const rate = percent(occupied, total);
  if (rate === null) return <span className="text-ink-500">No rooms set up</span>;
  return (
    <div className="flex items-center gap-3">
      <div className="h-1.5 w-24 overflow-hidden rounded-full bg-slate-100" aria-hidden>
        <div className="h-full rounded-full bg-brand-600" style={{ width: `${rate}%` }} />
      </div>
      <span className="tabular-nums text-ink-700">{occupied}/{total}</span>
    </div>
  );
}

/** Today in Rwanda, e.g. "Thursday 10 December 2026". */
export function todayLabel(): string {
  const [y, m, d] = kigaliToday().split("-").map(Number);
  return new Intl.DateTimeFormat("en-GB", { dateStyle: "full", timeZone: "UTC" }).format(new Date(Date.UTC(y, m - 1, d)));
}
