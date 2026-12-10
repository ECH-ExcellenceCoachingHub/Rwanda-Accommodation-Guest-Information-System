import { AppShell } from "@/components/shell/AppShell";
import { requireUser } from "@/server/auth";

export default async function PortalLayout({ children }: { children: React.ReactNode }) {
  const user = await requireUser("hotel");
  return <AppShell portal="hotel" user={user}>{children}</AppShell>;
}
