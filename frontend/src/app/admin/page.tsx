import { LinkButton } from "@/components/ui/Button";
import { Card, PageHeader } from "@/components/ui/Layout";
import { RegistryOverview } from "@/features/facilities/RegistryOverview";
import { requireUser } from "@/server/auth";

export const metadata = { title: "Central administration" };

export default async function AdminOverview() {
  const user = await requireUser("admin", "/admin");
  const isAdmin = user.roles.includes("PLATFORM_ADMIN");
  const isAuditor = user.roles.includes("SECURITY_AUDITOR");
  return (
    <div className="space-y-6">
      <PageHeader title="Central administration" description="Platform administration does not grant access to guest personal data." />
      {isAdmin && <RegistryOverview basePath="/admin/facilities" scopeLabel="national" />}
      {isAuditor && (
        <Card title="Audit and security monitoring">
          <p className="text-sm text-slate-700">Review who accessed or changed information, including denied attempts.</p>
          <LinkButton className="mt-3" href="/admin/audit">Open audit log</LinkButton>
        </Card>
      )}
    </div>
  );
}
