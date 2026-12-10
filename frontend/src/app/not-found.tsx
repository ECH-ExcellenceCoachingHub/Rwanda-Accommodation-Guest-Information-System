import { PublicFrame } from "@/components/shell/PublicFrame";
import { LinkButton } from "@/components/ui/Button";

export default function NotFound() {
  return (
    <PublicFrame>
      <h1 className="text-xl font-semibold text-navy-900">Not found</h1>
      <p className="mt-2 text-sm text-slate-700">The page or record does not exist, or you do not have access to it.</p>
      <LinkButton className="mt-4" href="/">Go to start</LinkButton>
    </PublicFrame>
  );
}
