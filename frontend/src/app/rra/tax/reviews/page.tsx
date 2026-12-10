import { ReviewsPage } from "@/features/taxintel/pages";

export const metadata = { title: "Tax reviews" };

export default function Page(props: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  return <ReviewsPage {...props} />;
}
