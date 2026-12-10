import Link from "next/link";

export type FacilitySection = "stays" | "guests" | "arrivals" | "rooms" | "qr" | "reports";

/** Section tabs shared by the facility pages of the hotel portal. */
export function FacilityTabs({ id, current }: { id: string; current: FacilitySection }) {
  const tabs: { key: FacilitySection; href: string; label: string }[] = [
    { key: "stays", href: `/hotel/facilities/${id}/stays`, label: "Front desk" },
    { key: "guests", href: `/hotel/facilities/${id}/guests`, label: "Guests" },
    { key: "arrivals", href: `/hotel/facilities/${id}/arrivals`, label: "Online arrivals" },
    { key: "rooms", href: `/hotel/facilities/${id}/rooms`, label: "Rooms" },
    { key: "qr", href: `/hotel/facilities/${id}/qr`, label: "QR code" },
    { key: "reports", href: `/hotel/facilities/${id}/reports`, label: "Daily reports" },
  ];
  return (
    <nav aria-label="Facility sections" className="mb-6 flex gap-1 overflow-x-auto border-b border-slate-200">
      {tabs.map((t) => (
        <Link key={t.key} href={t.href} aria-current={t.key === current ? "page" : undefined}
          className={t.key === current
            ? "whitespace-nowrap border-b-2 border-brand-700 px-3 py-2 text-sm font-medium text-navy-900"
            : "whitespace-nowrap border-b-2 border-transparent px-3 py-2 text-sm text-slate-600 hover:text-navy-900"}>
          {t.label}
        </Link>
      ))}
    </nav>
  );
}
