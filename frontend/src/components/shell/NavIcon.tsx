/** Line icons for the portal navigation (24px grid, 1.75 stroke). Decorative: the label carries the meaning. */
const PATHS: Record<string, string> = {
  dashboard: "M4 13h6V4H4zM14 20h6v-9h-6zM4 20h6v-3H4zM14 7h6V4h-6z",
  desk: "M3 10h18M5 10v9M19 10v9M8 6h8l1 4H7z M9 14h6",
  guests: "M16 19v-1a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4v1M9.5 10a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7M21 19v-1a4 4 0 0 0-3-3.87M15 3.13a3.5 3.5 0 0 1 0 6.75",
  building: "M4 21V5a1 1 0 0 1 1-1h9a1 1 0 0 1 1 1v16M15 9h4a1 1 0 0 1 1 1v11M3 21h18M8 8h3M8 12h3M8 16h3",
  plus: "M12 5v14M5 12h14",
  registry: "M4 6h16M4 12h16M4 18h10",
  report: "M8 3h8l4 4v13a1 1 0 0 1-1 1H8a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1zM15 3v5h5M10 13l2 2 4-4",
  exchange: "M7 7h11l-3-3M17 17H6l3 3M18 7v4M6 17v-4",
  chart: "M4 20V10M10 20V4M16 20v-7M22 20H2",
  shield: "M12 3l8 3v6c0 4.5-3.4 8.3-8 9-4.6-.7-8-4.5-8-9V6z M9 12l2 2 4-4",
  overview: "M3 12a9 9 0 1 0 18 0 9 9 0 0 0-18 0M12 7v5l3 2",
};

const BY_LABEL: Record<string, string> = {
  Dashboard: "dashboard",
  Overview: "overview",
  "Front desk": "desk",
  Guests: "guests",
  "My facilities": "building",
  "Register a facility": "plus",
  "Facility registry": "registry",
  "Reporting compliance": "report",
  "Information requests": "exchange",
  "Tax intelligence": "chart",
  "Audit log": "shield",
};

export function NavIcon({ label }: { label: string }) {
  const d = PATHS[BY_LABEL[label] ?? "registry"];
  return (
    <svg viewBox="0 0 24 24" width="18" height="18" aria-hidden className="shrink-0" fill="none" stroke="currentColor"
      strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round">
      <path d={d} />
    </svg>
  );
}
