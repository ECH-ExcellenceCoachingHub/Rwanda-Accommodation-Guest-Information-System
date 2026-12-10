import { AppShell } from "@/components/shell/AppShell";
import { requireUser } from "@/server/auth";

export default async function PortalLayout({ children }: { children: React.ReactNode }) {
  const user = await requireUser("rnp");
  return <AppShell portal="rnp" user={user}>{children}</AppShell>;
}
