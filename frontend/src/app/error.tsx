"use client";

import { Button } from "@/components/ui/Button";
import { Alert } from "@/components/ui/Feedback";

/** Unexpected errors: no internal details are shown; the digest helps support find the server log. */
export default function ErrorPage({ error, reset }: { error: Error & { digest?: string }; reset: () => void }) {
  return (
    <div className="mx-auto max-w-xl space-y-4 px-4 py-10">
      <h1 className="text-xl font-semibold text-navy-900">Something went wrong</h1>
      <Alert tone="error">
        The page could not be loaded. Please try again.
        {error.digest && <span className="mt-1 block text-xs">Reference: {error.digest}</span>}
      </Alert>
      <Button onClick={reset}>Try again</Button>
    </div>
  );
}
