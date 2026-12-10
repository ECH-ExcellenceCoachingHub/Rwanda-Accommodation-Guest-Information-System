import { LinkButton } from "@/components/ui/Button";
import { PageHeader } from "@/components/ui/Layout";
import { HotelDashboard, todayLabel } from "@/features/hotelops/Dashboard";
import { requireUser } from "@/server/auth";

export const metadata = { title: "Hotel dashboard" };

export default async function Page() {
  const user = await requireUser("hotel", "/hotel");
  return (
    <>
      <PageHeader
        title="Today"
        description={todayLabel()}
        actions={user.roles.includes("HOTEL_MANAGER") && (
          <LinkButton href="/hotel/register" variant="secondary">Register a facility</LinkButton>
        )}
      />
      <HotelDashboard />
    </>
  );
}
