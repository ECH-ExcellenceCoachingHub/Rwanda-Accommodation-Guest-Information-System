import { QrPage } from "@/features/selfreg/staff-pages";

export const metadata = { title: "QR code" };

export default function Page(props: { params: Promise<{ id: string }> }) {
  return <QrPage {...props} />;
}
