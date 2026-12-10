import { GuestListPage } from "@/features/guests/pages";

export const metadata = { title: "Guests" };

export default function Page(props: { params: Promise<{ id: string }>; searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  return <GuestListPage {...props} />;
}
