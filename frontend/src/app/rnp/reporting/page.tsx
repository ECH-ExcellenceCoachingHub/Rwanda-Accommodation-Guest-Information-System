import { CompliancePage } from "@/features/reporting/pages";

export const metadata = { title: "Reporting compliance" };

export default function Page(props: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  return <CompliancePage {...props} />;
}
