import { PageHeader } from "@/components/ui/Layout";
import { todayLabel } from "@/features/hotelops/Dashboard";
import { RnpDashboard } from "@/features/reporting/RnpDashboard";
import { requireUser } from "@/server/auth";

export const metadata = { title: "RNP dashboard" };

export default async function Page() {
  const user = await requireUser("rnp", "/rnp");
  const scope = user.jurisdictionDistrict
    ? `${user.jurisdictionDistrict} district`
    : user.jurisdictionProvince === "NATIONAL" ? "National" : user.jurisdictionProvince ?? "No jurisdiction assigned";
  return (
    <>
      <PageHeader title="Overview" description={`${scope} · ${todayLabel()}`} />
      <RnpDashboard user={user} />
    </>
  );
}
