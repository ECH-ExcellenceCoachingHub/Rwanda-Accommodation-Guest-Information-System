import { useId } from "react";
import { cn } from "@/lib/cn";

/**
 * RAGIS identity. The symbol is a roofline and doorway (accommodation) under a gold sun disc, on a
 * tile in Rwanda green, with a rule in the national colours (blue, yellow, green). It is an original
 * mark: it does not reproduce the national emblem or any institution's logo.
 *
 * Proportions follow the Government of Rwanda websites guideline (RISA): symbol-to-text gap 1/3 of
 * the symbol height, wordmark 1/2 of the symbol height, letter spacing -2%, clear space 1/3 all round.
 */
export function LogoSymbol({ size = 40, className, title }: { size?: number; className?: string; title?: string }) {
  const id = useId();
  return (
    <svg width={size} height={size} viewBox="0 0 64 64" className={cn("shrink-0", className)}
      role={title ? "img" : undefined} aria-hidden={title ? undefined : true} aria-label={title}>
      <defs>
        <linearGradient id={`${id}g`} x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="#2A7A4D" />
          <stop offset="1" stopColor="#174D30" />
        </linearGradient>
      </defs>
      <rect width="64" height="64" rx="15" fill={`url(#${id}g)`} />
      <circle cx="46.5" cy="17.5" r="5.5" fill="#FAD201" />
      <path d="M13 33.5 32 17l19 16.5" fill="none" stroke="#fff" strokeWidth="5" strokeLinecap="round" strokeLinejoin="round" />
      <path d="M19.5 31.5V48a3 3 0 0 0 3 3h7.5V40.5a2 2 0 0 1 2-2h0a2 2 0 0 1 2 2V51h7.5a3 3 0 0 0 3-3V31.5" fill="none"
        stroke="#fff" strokeWidth="5" strokeLinejoin="round" />
      <rect x="11" y="55" width="21" height="3" rx="1.5" fill="#00A1DE" />
      <rect x="32" y="55" width="10.5" height="3" rx="1.5" fill="#FAD201" />
      <rect x="42.5" y="55" width="10.5" height="3" rx="1.5" fill="#7FC29B" />
    </svg>
  );
}

/** Symbol plus wordmark. `inverse` for dark or green backgrounds. */
export function Logo({ size = 40, inverse = false, tagline = true, className }: {
  size?: number; inverse?: boolean; tagline?: boolean; className?: string;
}) {
  return (
    <span className={cn("inline-flex items-center", className)} style={{ gap: size / 3 }}>
      <LogoSymbol size={size} />
      <span className="flex flex-col justify-center leading-none">
        <span className={cn("font-extrabold", inverse ? "text-white" : "text-ink-900")}
          style={{ fontSize: size / 2, letterSpacing: "-0.02em", lineHeight: 1 }}>
          RAGIS
        </span>
        {tagline && (
          <span className={cn("mt-1 hidden font-medium sm:block", inverse ? "text-brand-100" : "text-ink-500")}
            style={{ fontSize: Math.max(10.5, size / 4.4) }}>
            Rwanda Accommodation &amp; Guest Information System
          </span>
        )}
      </span>
    </span>
  );
}
