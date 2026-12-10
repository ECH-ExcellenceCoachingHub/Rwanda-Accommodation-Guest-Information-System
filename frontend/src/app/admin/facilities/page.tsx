import { RegistryListPage } from "@/features/facilities/pages";

export const metadata = { title: "Facility registry" };

export default function Page({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  return <RegistryListPage portal="admin" title="Facility registry" searchParams={searchParams}
    description="Registry administration. Contains no guest personal data." />;
}
