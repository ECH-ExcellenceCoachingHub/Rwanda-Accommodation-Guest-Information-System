import Link from "next/link";
import { Alert } from "@/components/ui/Feedback";
import { PageHeader } from "@/components/ui/Layout";
import { RegistryOverview } from "@/features/facilities/RegistryOverview";
import { requireUser } from "@/server/auth";

export const metadata = { title: "RRA dashboard" };

export default async function RraDashboard() {
  await requireUser("rra", "/rra");
  return (
    <div className="space-y-6">
      <PageHeader title="Tax intelligence dashboard" description="Accommodation facility registry (national)." />
      <RegistryOverview basePath="/rra/facilities" scopeLabel="national" />
      <Alert tone="info" title="Occupancy and room-night analysis">
        See <Link className="underline" href="/rra/tax">Tax intelligence</Link> for room-nights per taxpayer. Occupancy
        information alone is never treated as proof of revenue or tax liability; indicators only suggest a human review.
      </Alert>
    </div>
  );
}
