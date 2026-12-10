import { NewGuestPage } from "@/features/guests/pages";

export const metadata = { title: "Register a guest" };

export default function Page(props: { params: Promise<{ id: string }> }) {
  return <NewGuestPage {...props} />;
}
