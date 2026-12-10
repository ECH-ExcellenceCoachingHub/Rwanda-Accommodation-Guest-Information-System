import { RegisterPage } from "@/features/selfreg/pages";

export const metadata = { title: "Guest registration", referrer: "no-referrer" as const };

export default function Page(props: { params: Promise<{ token: string }> }) {
  return <RegisterPage {...props} />;
}
