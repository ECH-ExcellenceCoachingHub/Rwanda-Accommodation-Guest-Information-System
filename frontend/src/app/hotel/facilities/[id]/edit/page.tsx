import { Card, PageHeader } from "@/components/ui/Layout";
import { Alert } from "@/components/ui/Feedback";
import { updateFacility } from "@/features/facilities/actions";
import { getCategories, getDistricts, getFacility } from "@/features/facilities/data";
import { FacilityProfileForm } from "@/features/facilities/FacilityProfileForm";
import { requireUser } from "@/server/auth";

export const metadata = { title: "Edit facility" };

export default async function EditFacility({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  const user = await requireUser("hotel", `/hotel/facilities/${id}/edit`);
  const [facility, districts, categories] = await Promise.all([getFacility(id), getDistricts(), getCategories()]);
  if (!user.roles.includes("HOTEL_MANAGER")) {
    return <Alert tone="error" title="Only facility managers can edit facility profiles." />;
  }
  return (
    <>
      <PageHeader title={`Edit ${facility.name}`} description={facility.facilityCode} />
      <Card>
        <FacilityProfileForm
          action={updateFacility.bind(null, id, facility.version ?? 0)}
          districts={districts}
          categories={categories}
          facility={facility}
          submitLabel="Save changes"
        />
      </Card>
    </>
  );
}
