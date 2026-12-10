import { NewRequestPage } from "@/features/exchange/pages";

export const metadata = { title: "New information request" };

export default function Page(props: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  return <NewRequestPage portal="rnp" {...props} />;
}
