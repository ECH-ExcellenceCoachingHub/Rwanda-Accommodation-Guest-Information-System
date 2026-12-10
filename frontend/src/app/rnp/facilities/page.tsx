import { RegistryListPage } from "@/features/facilities/pages";

export const metadata = { title: "Facility registry" };

export default function Page({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  return <RegistryListPage portal="rnp" title="Facility registry" searchParams={searchParams}
    description="Accommodation facilities within your jurisdiction. Searches are recorded in the audit log." />;
}
