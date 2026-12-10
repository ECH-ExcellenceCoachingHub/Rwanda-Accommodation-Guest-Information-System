import { ArrivalsPage } from "@/features/selfreg/staff-pages";

export const metadata = { title: "Online arrivals" };

export default function Page(props: {
  params: Promise<{ id: string }>;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  return <ArrivalsPage {...props} />;
}
