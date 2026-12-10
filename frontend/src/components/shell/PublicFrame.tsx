import type { ReactNode } from "react";
import Link from "next/link";
import { Logo } from "@/components/brand/Logo";
import { SiteFooter } from "./AppShell";

/** Frame for pages outside the portals (landing, sign-in errors, access denied). */
export function PublicFrame({ children, bare = false }: { children: ReactNode; bare?: boolean }) {
  return (
    <div className="flex min-h-screen flex-col">
      <div className="flag-rule" aria-hidden />
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-7xl items-center justify-between gap-4 px-4 py-3">
          <Link href="/" className="rounded-lg" aria-label="RAGIS home"><Logo size={38} /></Link>
          <Link href="/api/auth/login" prefetch={false}
            className="rounded-lg bg-brand-700 px-4 py-2 text-sm font-semibold text-white shadow-sm hover:bg-brand-800">
            Staff sign in
          </Link>
        </div>
      </header>
      <main id="main" className={bare ? "flex-1" : "mx-auto w-full max-w-7xl flex-1 px-4 py-10"}>
        {children}
      </main>
      <SiteFooter />
    </div>
  );
}
