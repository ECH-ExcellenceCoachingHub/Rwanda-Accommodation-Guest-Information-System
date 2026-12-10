import { CheckInPage } from "@/features/hotelops/pages";

export const metadata = { title: "Check in" };

export default function Page(props: {
  params: Promise<{ id: string }>;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  return <CheckInPage {...props} />;
}
