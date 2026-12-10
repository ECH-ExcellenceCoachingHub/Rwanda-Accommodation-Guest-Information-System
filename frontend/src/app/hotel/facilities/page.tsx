import { RegistryListPage } from "@/features/facilities/pages";

export const metadata = { title: "My facilities" };

export default function Page({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  return <RegistryListPage portal="hotel" title="My facilities" searchParams={searchParams}
    description="Facilities you are assigned to." />;
}
