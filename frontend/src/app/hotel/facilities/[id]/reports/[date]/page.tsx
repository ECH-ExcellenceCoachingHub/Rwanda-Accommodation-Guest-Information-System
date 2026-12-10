import { ReportDayPage } from "@/features/reporting/pages";

export const metadata = { title: "Daily report" };

export default function Page(props: {
  params: Promise<{ id: string; date: string }>;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  return <ReportDayPage {...props} />;
}
