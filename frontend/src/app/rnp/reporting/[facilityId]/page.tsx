import { FacilityReportsPage } from "@/features/reporting/pages";

export const metadata = { title: "Facility reports" };

export default function Page(props: {
  params: Promise<{ facilityId: string }>;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  return <FacilityReportsPage {...props} />;
}
