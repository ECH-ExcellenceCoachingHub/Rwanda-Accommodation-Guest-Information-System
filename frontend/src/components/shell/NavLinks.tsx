"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { cn } from "@/lib/cn";
import { isActive, type NavItem } from "./navigation";
import { NavIcon } from "./NavIcon";

export function NavLinks({ items }: { items: NavItem[] }) {
  const pathname = usePathname();
  return (
    <ul className="flex gap-1 overflow-x-auto md:flex-col">
      {items.map((item) => {
        const active = isActive(item, pathname);
        return (
          <li key={item.href}>
            <Link
              href={item.href}
              aria-current={active ? "page" : undefined}
              className={cn(
                "relative flex items-center gap-3 whitespace-nowrap rounded-lg px-3 py-2.5 text-sm font-medium transition-colors",
                active
                  ? "bg-brand-50 text-brand-800 before:absolute before:inset-y-2 before:left-0 before:w-1 before:rounded-full before:bg-brand-700"
                  : "text-ink-500 hover:bg-slate-100 hover:text-ink-900",
              )}
            >
              <NavIcon label={item.label} />
              {item.label}
            </Link>
          </li>
        );
      })}
    </ul>
  );
}
