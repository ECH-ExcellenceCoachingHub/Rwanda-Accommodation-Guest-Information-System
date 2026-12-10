import { RegistryDetailPage } from "@/features/facilities/pages";

export const metadata = { title: "Facility" };

export default function Page(props: { params: Promise<{ id: string }>; searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  return <RegistryDetailPage portal="hotel" {...props} />;
}
