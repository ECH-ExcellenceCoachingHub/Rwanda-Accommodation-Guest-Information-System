/**
 * Rwanda keeps Central Africa Time (UTC+02:00) all year, with no daylight saving, so a wall-clock
 * time entered at reception converts to an instant with a fixed offset.
 */
const KIGALI_OFFSET = "+02:00";
const LOCAL = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})(?::(\d{2}))?$/;

/** "2026-12-07T14:30" (Kigali wall clock) -> "2026-12-07T12:30:00.000Z"; null when not a real time. */
export function kigaliLocalToIso(value: string): string | null {
  const m = LOCAL.exec(value.trim());
  if (!m) return null;
  const [, y, mo, d, h, mi, s = "00"] = m;
  const date = new Date(`${y}-${mo}-${d}T${h}:${mi}:${s}${KIGALI_OFFSET}`);
  if (Number.isNaN(date.getTime())) return null;
  // Reject rolled-over values such as 2026-02-30 by checking the calendar date survives the round trip.
  const back = new Date(date.getTime() + 2 * 3600_000).toISOString();
  if (back.slice(0, 10) !== `${y}-${mo}-${d}` || back.slice(11, 16) !== `${h}:${mi}`) return null;
  return date.toISOString();
}

/** Today's date in Kigali as YYYY-MM-DD. */
export function kigaliToday(now: Date = new Date()): string {
  return new Intl.DateTimeFormat("en-CA", { timeZone: "Africa/Kigali" }).format(now);
}

/** The current Kigali wall-clock time for a datetime-local input, e.g. "2026-12-07T14:30". */
export function kigaliNowLocal(now: Date = new Date()): string {
  return new Date(now.getTime() + 2 * 3600_000).toISOString().slice(0, 16);
}

/** An ISO instant as a Kigali wall-clock value for a datetime-local input ("" when absent). */
export function isoToKigaliLocal(iso: string | null | undefined): string {
  if (!iso) return "";
  const t = new Date(iso).getTime();
  return Number.isNaN(t) ? "" : new Date(t + 2 * 3600_000).toISOString().slice(0, 16);
}

/** Adds days to a YYYY-MM-DD date. */
export function addDays(date: string, days: number): string {
  const d = new Date(`${date}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() + days);
  return d.toISOString().slice(0, 10);
}
