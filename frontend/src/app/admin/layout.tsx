import { AppShell } from "@/components/shell/AppShell";
import { requireUser } from "@/server/auth";

export default async function PortalLayout({ children }: { children: React.ReactNode }) {
  const user = await requireUser("admin");
  return <AppShell portal="admin" user={user}>{children}</AppShell>;
}
