import { ReportsPage } from "@/features/reporting/pages";

export const metadata = { title: "Daily reports" };

export default function Page(props: { params: Promise<{ id: string }> }) {
  return <ReportsPage {...props} />;
}
