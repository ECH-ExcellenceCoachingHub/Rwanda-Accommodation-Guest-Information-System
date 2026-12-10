import { RequestDataPage } from "@/features/exchange/pages";

export const metadata = { title: "Approved data" };

export default function Page(props: { params: Promise<{ id: string }> }) {
  return <RequestDataPage portal="rra" {...props} />;
}
