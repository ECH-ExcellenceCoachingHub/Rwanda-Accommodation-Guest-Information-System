import Link from "next/link";
import { Card, PageHeader } from "@/components/ui/Layout";
import { Alert } from "@/components/ui/Feedback";
import { BusinessRegistration } from "@/features/facilities/BusinessRegistration";
import { getMyBusinesses } from "@/features/facilities/data";
import { requireUser } from "@/server/auth";

export const metadata = { title: "Register a facility" };

export default async function RegisterStart() {
  const user = await requireUser("hotel", "/hotel/register");
  if (!user.roles.includes("HOTEL_MANAGER")) {
    return <Alert tone="error" title="Only hotel managers can register facilities." />;
  }
  const businesses = await getMyBusinesses();
  return (
    <div className="space-y-6">
      <PageHeader title="Register a facility"
        description="Each premises is registered separately and receives its own RAGIS Facility ID." />
      {businesses.length > 0 && (
        <Card title="Add premises to a business you represent">
          <ul className="divide-y divide-slate-100">
            {businesses.map((b) => (
              <li key={b.id} className="flex items-center justify-between py-2 text-sm">
                <span>{b.legalName}<span className="block font-mono text-xs text-slate-500">TIN {b.tin}</span></span>
                <Link className="font-medium text-navy-700 hover:underline" href={`/hotel/register/facility?businessId=${b.id}`}>
                  Register premises
                </Link>
              </li>
            ))}
          </ul>
        </Card>
      )}
      <Card title={businesses.length > 0 ? "Or register a new business" : "Step 1 — Business (taxpayer)"}>
        <BusinessRegistration />
      </Card>
    </div>
  );
}
