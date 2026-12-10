import Link from "next/link";
import { Cell, DashboardSection, DashboardTable, FigureStrip, plural, TaskList, type Task } from "@/components/ui/Dashboard";
import { formatDate, formatDateTime, humanize } from "@/lib/format";
import { hasRole } from "@/server/auth";
import type { SessionUser } from "@/server/session";
import { getStatusCounts, searchFacilities } from "@/features/facilities/data";
import { getAllRequests } from "@/features/exchange/data";
import { searchAudit } from "./data";

/** Central administration home: the registry work queue for administrators, access monitoring for auditors. */
export async function AdminDashboard({ user }: { user: SessionUser }) {
  const isAdmin = hasRole(user, "PLATFORM_ADMIN");
  const isAuditor = hasRole(user, "SECURITY_AUDITOR");
  return (
    <div className="space-y-10">
      {isAdmin && <RegistryWork />}
      {isAuditor && <AccessMonitoring />}
      {!isAdmin && !isAuditor && (
        <p className="rounded-xl border border-slate-200 bg-white px-5 py-4 text-sm text-ink-500">
          Your account has no administration role. Ask a platform administrator to assign one.
        </p>
      )}
    </div>
  );
}

async function RegistryWork() {
  const [counts, pending] = await Promise.all([getStatusCounts(), searchFacilities({ status: "PENDING_VERIFICATION" })]);
  const waiting = pending.items ?? [];
  const tasks: Task[] = waiting.slice(0, 8).map((f) => ({
    key: f.id!, href: `/admin/facilities/${f.id}`, action: "Verify",
    text: <>{f.name} <span className="text-ink-500">· {f.categoryName} · {f.address?.districtName}</span>
      <span className="block text-xs text-ink-500">Registered {formatDate(f.createdAt?.slice(0, 10))} by {f.business?.tradingName ?? f.business?.legalName}</span></>,
  }));
  if ((pending.totalItems ?? 0) > waiting.slice(0, 8).length) {
    tasks.push({ key: "more", href: "/admin/facilities?status=PENDING_VERIFICATION", action: "See all",
      text: `${(pending.totalItems ?? 0) - 8} more facilities are waiting for verification.` });
  }
  const byStatus = counts.byStatus ?? {};
  return (
    <>
      <FigureStrip label="National facility registry" items={[
        { label: "Registered facilities", value: counts.total ?? 0, href: "/admin/facilities" },
        { label: "Active", value: byStatus.ACTIVE ?? 0, href: "/admin/facilities?status=ACTIVE" },
        { label: "Waiting for verification", value: byStatus.PENDING_VERIFICATION ?? 0,
          warn: (byStatus.PENDING_VERIFICATION ?? 0) > 0, href: "/admin/facilities?status=PENDING_VERIFICATION" },
        { label: "Suspended or closed", value: (byStatus.SUSPENDED ?? 0) + (byStatus.CLOSED ?? 0),
          detail: `${byStatus.REJECTED ?? 0} rejected`, href: "/admin/facilities?status=SUSPENDED" },
      ]} />
      <DashboardSection title="Facilities to verify" link={{ href: "/admin/facilities?status=PENDING_VERIFICATION", label: "Registry" }}>
        <TaskList tasks={tasks} empty="No facilities are waiting for verification." />
      </DashboardSection>
    </>
  );
}

async function AccessMonitoring() {
  const [denied, failures, requests] = await Promise.all([
    searchAudit({ outcome: "DENIED" }), searchAudit({ outcome: "FAILURE" }), getAllRequests(0),
  ]);
  const deniedItems = denied.items ?? [];
  const openRequests = (requests.items ?? []).filter((r) => r.status === "SUBMITTED").length;
  const approved = (requests.items ?? []).filter((r) => r.status === "APPROVED").length;
  return (
    <>
      <FigureStrip label="Access monitoring" items={[
        { label: "Denied attempts", value: denied.totalItems ?? 0, warn: (denied.totalItems ?? 0) > 0, detail: "All time",
          href: "/admin/audit?outcome=DENIED" },
        { label: "Failed operations", value: failures.totalItems ?? 0, detail: "All time", href: "/admin/audit?outcome=FAILURE" },
        { label: "Requests under review", value: openRequests, detail: "Most recent 25", href: "/admin/requests" },
        { label: "Approved requests", value: approved, detail: "Data released, most recent 25", href: "/admin/requests" },
      ]} />
      <DashboardSection title="Latest denied attempts" link={{ href: "/admin/audit?outcome=DENIED", label: "Audit log" }}>
        {deniedItems.length === 0 ? (
          <p className="rounded-xl border border-slate-200 bg-white px-5 py-4 text-sm text-ink-500">No denied access attempts recorded.</p>
        ) : (
          <DashboardTable caption="Latest denied access attempts" minWidth={640} head={[
            { label: "When" }, { label: "Who" }, { label: "Action" }, { label: "Resource" },
          ]}>
            {deniedItems.slice(0, 8).map((e) => (
              <tr key={e.id}>
                <Cell className="whitespace-nowrap tabular-nums text-ink-700">{formatDateTime(e.occurredAt)}</Cell>
                <Cell>
                  <span className="font-medium text-ink-900">{e.actorUsername ?? "Anonymous"}</span>
                  {e.actorInstitution && <span className="block text-xs text-ink-500">{e.actorInstitution}</span>}
                </Cell>
                <Cell className="text-ink-700">{humanize(e.action)}</Cell>
                <Cell className="font-mono text-xs text-ink-500">{e.requestPath ?? e.resourceType}</Cell>
              </tr>
            ))}
          </DashboardTable>
        )}
      </DashboardSection>
      <p className="text-xs text-ink-500">
        {plural(denied.totalItems ?? 0, "denied attempt")} in the log. Auditors see who accessed or changed information;{" "}
        <Link href="/admin/audit" className="underline">filter the full audit log</Link> for details.
      </p>
    </>
  );
}
