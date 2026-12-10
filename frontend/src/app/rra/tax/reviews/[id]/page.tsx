import { ReviewPage } from "@/features/taxintel/pages";

export const metadata = { title: "Tax review" };

export default function Page(props: {
  params: Promise<{ id: string }>;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  return <ReviewPage {...props} />;
}
