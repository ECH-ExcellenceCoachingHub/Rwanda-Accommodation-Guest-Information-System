import { AppShell } from "@/components/shell/AppShell";
import { requireUser } from "@/server/auth";

export default async function PortalLayout({ children }: { children: React.ReactNode }) {
  const user = await requireUser("rra");
  return <AppShell portal="rra" user={user}>{children}</AppShell>;
}
