import { AuditRequestsPage } from "@/features/exchange/pages";

export const metadata = { title: "Information requests" };

export default function Page(props: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  return <AuditRequestsPage {...props} />;
}
