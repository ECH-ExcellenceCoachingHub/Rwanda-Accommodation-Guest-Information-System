import { StayDetailPage } from "@/features/hotelops/pages";

export const metadata = { title: "Stay" };

export default function Page(props: {
  params: Promise<{ id: string; stayId: string }>;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  return <StayDetailPage {...props} />;
}
