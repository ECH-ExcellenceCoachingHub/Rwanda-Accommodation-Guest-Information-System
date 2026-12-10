import { LinkButton } from "@/components/ui/Button";
import { Alert } from "@/components/ui/Feedback";
import { PageHeader } from "@/components/ui/Layout";
import { RegistryOverview } from "@/features/facilities/RegistryOverview";
import { requireUser } from "@/server/auth";

export const metadata = { title: "Hotel dashboard" };

export default async function HotelDashboard() {
  const user = await requireUser("hotel", "/hotel");
  return (
    <div className="space-y-6">
      <PageHeader
        title="Dashboard"
        description="Your facilities at a glance."
        actions={user.roles.includes("HOTEL_MANAGER") && <LinkButton href="/hotel/register">Register a facility</LinkButton>}
      />
      <RegistryOverview basePath="/hotel/facilities" scopeLabel="facilities you are assigned to" />
      <Alert tone="info" title="Guest registration, rooms and daily reporting">
        These functions are being built and will appear here when available. Occupancy figures will only be shown
        once they are calculated from real stay records.
      </Alert>
    </div>
  );
}
