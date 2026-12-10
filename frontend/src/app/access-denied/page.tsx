import { PublicFrame } from "@/components/shell/PublicFrame";
import { Alert } from "@/components/ui/Feedback";

export const metadata = { title: "Access denied" };

export default function AccessDenied() {
  return (
    <PublicFrame>
      <div className="max-w-xl space-y-4">
        <h1 className="text-xl font-semibold text-navy-900">Access denied</h1>
        <Alert tone="error" title="Your account does not have access to this area.">
          Access depends on your institution, role and, where applicable, your assigned facility or jurisdiction.
          If you believe this is wrong, contact your institution&apos;s RAGIS administrator.
        </Alert>
        <form action="/api/auth/logout" method="post">
          <button className="text-sm font-medium text-navy-700 underline" type="submit">Sign out</button>
        </form>
      </div>
    </PublicFrame>
  );
}
