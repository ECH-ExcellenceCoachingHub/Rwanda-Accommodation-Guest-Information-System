const TIME_ZONE = "Africa/Kigali";

/** Formats an ISO timestamp in Rwanda time, e.g. "7 Dec 2026, 14:05". */
export function formatDateTime(value: string | null | undefined): string {
  if (!value) return "—";
  return new Intl.DateTimeFormat("en-GB", {
    dateStyle: "medium",
    timeStyle: "short",
    timeZone: TIME_ZONE,
  }).format(new Date(value));
}

/** Formats an ISO date (YYYY-MM-DD) without timezone shifting. */
export function formatDate(value: string | null | undefined): string {
  if (!value) return "—";
  const [y, m, d] = value.split("-").map(Number);
  return new Intl.DateTimeFormat("en-GB", { dateStyle: "medium", timeZone: "UTC" }).format(
    new Date(Date.UTC(y, m - 1, d)),
  );
}

/** "PENDING_VERIFICATION" -> "Pending verification" */
export function humanize(code: string | null | undefined): string {
  if (!code) return "—";
  const text = code.toLowerCase().replaceAll("_", " ");
  return text.charAt(0).toUpperCase() + text.slice(1);
}

/** "RRA_ANALYST" -> "RRA analyst": institution acronyms stay upper case. */
export function roleLabel(role: string): string {
  return humanize(role).replace(/^(Rra|Rnp)\b/, (m) => m.toUpperCase());
}
