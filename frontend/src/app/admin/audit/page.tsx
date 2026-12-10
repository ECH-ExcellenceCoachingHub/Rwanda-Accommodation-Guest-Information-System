import { Button, LinkButton } from "@/components/ui/Button";
import { SelectField, TextField } from "@/components/ui/Field";
import { Alert, EmptyState } from "@/components/ui/Feedback";
import { PageHeader } from "@/components/ui/Layout";
import { Pagination, Table, Td } from "@/components/ui/Table";
import { searchAudit, type AuditFilter } from "@/features/audit/data";
import { formatDateTime, humanize } from "@/lib/format";
import { requireUser } from "@/server/auth";
import { cn } from "@/lib/cn";

export const metadata = { title: "Audit log" };

const CODE = /^[A-Z_]{1,64}$/;

export default async function AuditLogPage({ searchParams }: { searchParams: Promise<Record<string, string | undefined>> }) {
  const user = await requireUser("admin", "/admin/audit");
  if (!user.roles.includes("SECURITY_AUDITOR")) {
    return <Alert tone="error" title="The audit log is available to security auditors only." />;
  }
  const q = await searchParams;
  const filter: AuditFilter = {
    action: q.action && CODE.test(q.action) ? q.action : undefined,
    resourceType: q.resourceType && CODE.test(q.resourceType) ? q.resourceType : undefined,
    outcome: ["SUCCESS", "DENIED", "FAILURE"].includes(q.outcome ?? "") ? q.outcome : undefined,
    page: Math.max(0, Number.parseInt(q.page ?? "0", 10) || 0),
  };
  const page = await searchAudit(filter);
  const items = page.items ?? [];
  const hrefFor = (p: number) => {
    const params = new URLSearchParams(Object.entries({ ...filter, page: p }).filter(([, v]) => v !== undefined).map(([k, v]) => [k, String(v)]));
    return `/admin/audit?${params}`;
  };
  return (
    <>
      <PageHeader title="Audit log" description="Append-only record of access and changes. Your queries are themselves audited." />
      <form method="get" className="mb-4 grid grid-cols-1 gap-3 rounded-lg border border-slate-200 bg-white p-4 sm:grid-cols-4">
        <TextField label="Action" name="action" defaultValue={filter.action} placeholder="e.g. FACILITY_VIEWED" />
        <TextField label="Resource type" name="resourceType" defaultValue={filter.resourceType} placeholder="e.g. FACILITY" />
        <SelectField label="Outcome" name="outcome" defaultValue={filter.outcome ?? ""}>
          <option value="">Any</option>
          <option value="SUCCESS">Success</option>
          <option value="DENIED">Denied</option>
          <option value="FAILURE">Failure</option>
        </SelectField>
        <div className="flex items-end gap-2">
          <Button type="submit">Filter</Button>
          <LinkButton variant="ghost" href="/admin/audit">Clear</LinkButton>
        </div>
      </form>
      {items.length === 0 ? (
        <EmptyState title="No audit entries match these filters" />
      ) : (
        <>
          <Table caption="Audit log entries" head={["Time", "Actor", "Action", "Resource", "Outcome"]}>
            {items.map((e) => (
              <tr key={e.id}>
                <Td className="whitespace-nowrap">{formatDateTime(e.occurredAt)}<span className="block font-mono text-xs text-slate-400">#{e.sequence}</span></Td>
                <Td>{e.actorUsername ?? e.actorSubject ?? "anonymous"}<span className="block text-xs text-slate-500">{e.actorInstitution} {e.actorRoles && `· ${e.actorRoles}`}</span></Td>
                <Td><span className="font-mono text-xs">{e.action}</span><span className="block text-xs text-slate-500">{e.requestPath}</span></Td>
                <Td>{humanize(e.resourceType)}<span className="block font-mono text-xs text-slate-500">{e.resourceId}</span></Td>
                <Td>
                  <span className={cn("rounded px-1.5 py-0.5 text-xs font-medium",
                    e.outcome === "SUCCESS" ? "bg-brand-50 text-brand-800" : "bg-red-50 text-red-800")}>
                    {humanize(e.outcome)}
                  </span>
                </Td>
              </tr>
            ))}
          </Table>
          <Pagination page={page.page ?? 0} totalPages={page.totalPages ?? 1} totalItems={page.totalItems ?? 0} hrefFor={hrefFor} />
        </>
      )}
    </>
  );
}
