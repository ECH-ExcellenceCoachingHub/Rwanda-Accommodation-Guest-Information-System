import type { Portal } from "@/server/auth";

/**
 * `match` lists extra path patterns (strings, so items can be passed to client components) that
 * also make the item current; `*` stands for one path segment. `except` patterns win over prefix
 * matches, so a section page (/hotel/facilities/x/stays) highlights its own item, not the parent.
 */
export type NavItem = { href: string; label: string; roles?: string[]; match?: string[]; except?: string[] };

function pattern(p: string): RegExp {
  const body = p.split("/").map((s) => (s === "*" ? "[^/]+" : s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"))).join("/");
  return new RegExp(`^${body}(/|$)`);
}

/** Whether a navigation item is the current section for `pathname`. */
export function isActive(item: NavItem, pathname: string): boolean {
  if (item.except?.some((p) => pattern(p).test(pathname))) return false;
  if (item.match?.some((p) => pattern(p).test(pathname))) return true;
  const root = item.href.split("/").length === 2;
  return root ? pathname === item.href : pathname === item.href || pathname.startsWith(`${item.href}/`);
}

const FACILITY_SECTIONS = ["/hotel/facilities/*/stays", "/hotel/facilities/*/rooms", "/hotel/facilities/*/guests",
  "/hotel/facilities/*/arrivals", "/hotel/facilities/*/qr", "/hotel/facilities/*/reports"];

export const PORTAL_TITLES: Record<Portal, string> = {
  hotel: "Hotel Management Portal",
  rnp: "RNP Portal",
  rra: "RRA Portal",
  admin: "Central Administration",
};

/** Navigation per portal. `roles` hides links the user cannot use; the API still enforces access. */
export const PORTAL_NAV: Record<Portal, NavItem[]> = {
  hotel: [
    { href: "/hotel", label: "Dashboard" },
    { href: "/hotel/front-desk", label: "Front desk", match: ["/hotel/facilities/*/stays", "/hotel/facilities/*/rooms", "/hotel/facilities/*/reports"] },
    { href: "/hotel/guests", label: "Guests", match: ["/hotel/facilities/*/guests", "/hotel/facilities/*/arrivals", "/hotel/facilities/*/qr"] },
    { href: "/hotel/facilities", label: "My facilities", except: FACILITY_SECTIONS },
    { href: "/hotel/register", label: "Register a facility", roles: ["HOTEL_MANAGER"] },
  ],
  rnp: [
    { href: "/rnp", label: "Dashboard" },
    { href: "/rnp/facilities", label: "Facility registry" },
    { href: "/rnp/reporting", label: "Reporting compliance" },
    { href: "/rnp/requests", label: "Information requests" },
  ],
  rra: [
    { href: "/rra", label: "Dashboard" },
    { href: "/rra/tax", label: "Tax intelligence" },
    { href: "/rra/facilities", label: "Facility registry" },
    { href: "/rra/requests", label: "Information requests" },
  ],
  admin: [
    { href: "/admin", label: "Overview" },
    { href: "/admin/facilities", label: "Facility registry", roles: ["PLATFORM_ADMIN"] },
    { href: "/admin/audit", label: "Audit log", roles: ["SECURITY_AUDITOR"] },
    { href: "/admin/requests", label: "Information requests", roles: ["SECURITY_AUDITOR"] },
  ],
};
