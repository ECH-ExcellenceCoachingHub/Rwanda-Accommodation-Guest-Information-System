import { ArrivalPage } from "@/features/selfreg/staff-pages";

export const metadata = { title: "Online arrival" };

export default function Page(props: { params: Promise<{ id: string; arrivalId: string }> }) {
  return <ArrivalPage {...props} />;
}
