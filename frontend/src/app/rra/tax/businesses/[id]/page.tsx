import { BusinessTaxPage } from "@/features/taxintel/pages";

export const metadata = { title: "Taxpayer analysis" };

export default function Page(props: { params: Promise<{ id: string }> }) {
  return <BusinessTaxPage {...props} />;
}
