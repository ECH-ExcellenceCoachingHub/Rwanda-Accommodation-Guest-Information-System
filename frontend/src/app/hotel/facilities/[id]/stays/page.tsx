import { StaysPage } from "@/features/hotelops/pages";

export const metadata = { title: "Front desk" };

export default function Page(props: {
  params: Promise<{ id: string }>;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  return <StaysPage {...props} />;
}
