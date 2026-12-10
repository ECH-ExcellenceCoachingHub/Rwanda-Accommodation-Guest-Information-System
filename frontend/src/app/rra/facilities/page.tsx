import { RegistryListPage } from "@/features/facilities/pages";

export const metadata = { title: "Facility registry" };

export default function Page({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  return <RegistryListPage portal="rra" title="Facility registry" searchParams={searchParams}
    description="Registered accommodation facilities and their owning businesses. Searches are recorded in the audit log." />;
}
