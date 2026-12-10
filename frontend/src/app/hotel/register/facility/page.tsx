import { redirect } from "next/navigation";
import { Card, PageHeader } from "@/components/ui/Layout";
import { Alert, SyntheticDataNotice } from "@/components/ui/Feedback";
import { registerFacility } from "@/features/facilities/actions";
import { getBusiness, getCategories, getDistricts } from "@/features/facilities/data";
import { FacilityProfileForm } from "@/features/facilities/FacilityProfileForm";
import { requireUser } from "@/server/auth";
import { humanize } from "@/lib/format";

export const metadata = { title: "Register premises" };

const UUID = /^[0-9a-f-]{36}$/i;

export default async function RegisterFacility({ searchParams }: { searchParams: Promise<{ businessId?: string }> }) {
  await requireUser("hotel", "/hotel/register");
  const { businessId } = await searchParams;
  if (!businessId || !UUID.test(businessId)) redirect("/hotel/register");
  const [business, districts, categories] = await Promise.all([getBusiness(businessId), getDistricts(), getCategories()]);
  return (
    <div className="space-y-6">
      <PageHeader title="Step 2 — Premises" description={`${business.legalName} · TIN ${business.tin}`} />
      {business.syntheticRegistryData && <SyntheticDataNotice source={business.registrySource ?? "mock"} />}
      {business.tinVerificationStatus !== "REGISTRY_MATCHED" && (
        <Alert tone="warning" title={`TIN status: ${humanize(business.tinVerificationStatus)}`}>
          The business details were entered manually and will be reviewed.
        </Alert>
      )}
      <Card>
        <FacilityProfileForm action={registerFacility.bind(null, businessId)} districts={districts}
          categories={categories} submitLabel="Register facility" />
      </Card>
    </div>
  );
}
