import { RoomsPage } from "@/features/hotelops/pages";

export const metadata = { title: "Rooms" };

export default function Page(props: { params: Promise<{ id: string }> }) {
  return <RoomsPage {...props} />;
}
