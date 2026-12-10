import { PageHeader } from "@/components/ui/Layout";
import { AdminDashboard } from "@/features/audit/AdminDashboard";
import { todayLabel } from "@/features/hotelops/Dashboard";
import { requireUser } from "@/server/auth";

export const metadata = { title: "Central administration" };

export default async function Page() {
  const user = await requireUser("admin", "/admin");
  return (
    <>
      <PageHeader title="Overview"
        description={`${todayLabel()} · Platform administration does not grant access to guest personal data.`} />
      <AdminDashboard user={user} />
    </>
  );
}
