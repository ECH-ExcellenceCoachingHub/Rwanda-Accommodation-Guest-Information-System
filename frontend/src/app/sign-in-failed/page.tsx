import { PublicFrame } from "@/components/shell/PublicFrame";
import { LinkButton } from "@/components/ui/Button";
import { Alert } from "@/components/ui/Feedback";

export const metadata = { title: "Sign-in failed" };

const REASONS: Record<string, string> = {
  state: "The sign-in request could not be matched to this browser. Please start again.",
  expired: "The sign-in request expired. Please start again.",
  token: "The identity provider did not confirm the sign-in.",
  profile: "Your account could not be loaded from RAGIS.",
};

export default async function SignInFailed({ searchParams }: { searchParams: Promise<{ reason?: string }> }) {
  const { reason } = await searchParams;
  return (
    <PublicFrame>
      <div className="max-w-xl space-y-4">
        <h1 className="text-xl font-semibold text-navy-900">Sign-in failed</h1>
        <Alert tone="error">{(reason && REASONS[reason]) ?? "Sign-in could not be completed."}</Alert>
        <LinkButton href="/api/auth/login" prefetch={false}>Try again</LinkButton>
      </div>
    </PublicFrame>
  );
}
