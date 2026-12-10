import { GuestDetailPage } from "@/features/guests/pages";

export const metadata = { title: "Guest" };

export default function Page(props: {
  params: Promise<{ id: string; guestId: string }>;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  return <GuestDetailPage {...props} />;
}
