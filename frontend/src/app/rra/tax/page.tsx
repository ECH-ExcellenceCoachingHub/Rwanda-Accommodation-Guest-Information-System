import { TaxOverviewPage } from "@/features/taxintel/pages";

export const metadata = { title: "Tax intelligence" };

export default function Page(props: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  return <TaxOverviewPage {...props} />;
}
