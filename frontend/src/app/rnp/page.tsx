import { PageHeader } from "@/components/ui/Layout";
import { RegistryOverview } from "@/features/facilities/RegistryOverview";
import { requireUser } from "@/server/auth";

export const metadata = { title: "RNP dashboard" };

export default async function RnpDashboard() {
  const user = await requireUser("rnp", "/rnp");
  const scope = user.jurisdictionDistrict
    ? `${user.jurisdictionDistrict} district`
    : user.jurisdictionProvince === "NATIONAL" ? "national" : user.jurisdictionProvince ?? "no jurisdiction assigned";
  return (
    <div className="space-y-6">
      <PageHeader title="Operational dashboard" description={`Jurisdiction: ${scope}`} />
      <RegistryOverview basePath="/rnp/facilities" scopeLabel={scope} />
    </div>
  );
}
