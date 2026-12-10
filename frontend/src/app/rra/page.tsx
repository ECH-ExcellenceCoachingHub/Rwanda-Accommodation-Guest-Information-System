import { LinkButton } from "@/components/ui/Button";
import { PageHeader } from "@/components/ui/Layout";
import { todayLabel } from "@/features/hotelops/Dashboard";
import { RraDashboard } from "@/features/taxintel/RraDashboard";
import { requireUser } from "@/server/auth";

export const metadata = { title: "RRA dashboard" };

export default async function Page() {
  const user = await requireUser("rra", "/rra");
  return (
    <>
      <PageHeader title="Overview" description={`National · ${todayLabel()}`}
        actions={<LinkButton href="/rra/tax" variant="secondary">Tax intelligence</LinkButton>} />
      <RraDashboard user={user} />
    </>
  );
}
