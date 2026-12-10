import { RequestDetailPage } from "@/features/exchange/pages";

export const metadata = { title: "Information request" };

export default function Page(props: {
  params: Promise<{ id: string }>;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  return <RequestDetailPage portal="admin" {...props} />;
}
