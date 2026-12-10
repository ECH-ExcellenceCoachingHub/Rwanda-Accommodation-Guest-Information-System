import type { ReactNode } from "react";
import Link from "next/link";
import { Logo } from "@/components/brand/Logo";
import { roleLabel } from "@/lib/format";
import type { Portal } from "@/server/auth";
import type { SessionUser } from "@/server/session";
import { NavLinks } from "./NavLinks";
import { PORTAL_NAV, PORTAL_TITLES } from "./navigation";

/** Kept for pages that still import the old name; renders the full logo. */
export function Wordmark({ inverse = false }: { inverse?: boolean }) {
  return <Logo size={36} inverse={inverse} />;
}

function initials(name: string): string {
  const parts = name.split(/[.\s_-]+/).filter(Boolean);
  return (parts.length > 1 ? parts[0][0] + parts[1][0] : name.slice(0, 2)).toUpperCase();
}

/** Footer shared by every page: identity, status of this environment, and who proposes the system. */
export function SiteFooter() {
  return (
    <footer className="border-t border-slate-200 bg-white">
      <div className="mx-auto flex max-w-7xl flex-col gap-2 px-4 py-6 text-xs text-ink-500 sm:flex-row sm:items-center sm:justify-between">
        <p>
          <span className="font-semibold text-ink-700">RAGIS</span> · Rwanda Accommodation &amp; Guest Information System
        </p>
        <p>Development build · all data shown is synthetic · proposed by Excellence Coaching Hub Ltd. for institutional review</p>
      </div>
    </footer>
  );
}

export function AppShell({ portal, user, children }: { portal: Portal; user: SessionUser; children: ReactNode }) {
  const nav = PORTAL_NAV[portal].filter((item) => !item.roles || item.roles.some((r) => user.roles.includes(r)));
  const scope = [user.jurisdictionDistrict, user.jurisdictionProvince].filter(Boolean).join(", ");
  return (
    <div className="flex min-h-screen flex-col">
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-2 focus:top-2 focus:z-50 focus:rounded focus:bg-white focus:px-3 focus:py-2">
        Skip to content
      </a>
      <div className="flag-rule" aria-hidden />
      <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/95 backdrop-blur supports-[backdrop-filter]:bg-white/80">
        <div className="mx-auto flex max-w-7xl items-center justify-between gap-4 px-4 py-3">
          <div className="flex min-w-0 items-center gap-4">
            <Link href={`/${portal}`} className="rounded-lg" aria-label="RAGIS home">
              <Logo size={38} />
            </Link>
            <span className="hidden h-8 w-px bg-slate-200 lg:block" aria-hidden />
            <span className="hidden rounded-full bg-brand-50 px-3 py-1 text-xs font-semibold text-brand-800 ring-1 ring-inset ring-brand-200 lg:inline">
              {PORTAL_TITLES[portal]}
            </span>
          </div>
          <div className="flex items-center gap-3">
            <div className="hidden text-right sm:block">
              <p className="text-sm font-semibold text-ink-900">{user.username}</p>
              <p className="text-xs text-ink-500">
                {user.roles.map(roleLabel).join(", ")}
                {scope && ` · ${scope}`}
              </p>
            </div>
            <span aria-hidden className="grid h-9 w-9 place-items-center rounded-full bg-brand-700 text-xs font-bold text-white ring-2 ring-gold-400/70">
              {initials(user.username)}
            </span>
            <form action="/api/auth/logout" method="post">
              <button type="submit" className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm font-medium text-ink-700 hover:bg-slate-50">
                Sign out
              </button>
            </form>
          </div>
        </div>
      </header>
      <div className="mx-auto flex w-full max-w-7xl flex-1 flex-col gap-6 px-4 pb-12 pt-6 md:flex-row">
        <nav aria-label={PORTAL_TITLES[portal]} className="md:w-60 md:shrink-0">
          <div className="rounded-xl border border-slate-200 bg-white p-2 shadow-sm md:sticky md:top-24">
            <p className="mb-1 hidden px-3 pb-1 pt-2 text-[11px] font-semibold uppercase tracking-wider text-ink-500 md:block">
              {PORTAL_TITLES[portal]}
            </p>
            <NavLinks items={nav} />
          </div>
        </nav>
        <main id="main" className="min-w-0 flex-1">
          {children}
        </main>
      </div>
      <SiteFooter />
    </div>
  );
}
