import { redirect } from "next/navigation";
import Link from "next/link";
import { PublicFrame } from "@/components/shell/PublicFrame";
import { LogoSymbol } from "@/components/brand/Logo";
import { getCurrentUser, portalFor } from "@/server/auth";

const AUDIENCES = [
  {
    title: "Accommodation facilities",
    body: "Register your facility, set up rooms, register and check in guests, accept online arrivals by QR code and submit daily reports.",
    points: ["Front desk and room occupancy", "Guest identity verification", "Daily reporting"],
  },
  {
    title: "Rwanda National Police",
    body: "Verify facilities in your jurisdiction, follow reporting compliance and obtain guest information through reviewed, logged requests.",
    points: ["Facility verification", "Reporting compliance", "Approved information requests"],
  },
  {
    title: "Rwanda Revenue Authority",
    body: "Analyse room-nights per taxpayer from records, reports and declarations side by side, with human review of every indicator.",
    points: ["Occupancy statistics", "Indicators, not accusations", "Two-person verified findings"],
  },
];

const PRINCIPLES = [
  { k: "Need to know", v: "Each institution sees only what its role and jurisdiction allow." },
  { k: "Every access recorded", v: "Views, searches and data deliveries are written to an append-only audit trail." },
  { k: "Personal data protected", v: "Identity documents are encrypted; guests are never exposed across facilities." },
];

export default async function Home() {
  const user = await getCurrentUser();
  if (user) {
    const portal = portalFor(user);
    redirect(portal ? `/${portal}` : "/access-denied");
  }
  return (
    <PublicFrame bare>
      <section className="relative overflow-hidden bg-gradient-to-br from-brand-800 via-brand-700 to-[#1b5a6e] text-white">
        <div aria-hidden className="absolute -right-24 -top-24 h-96 w-96 rounded-full bg-gold-400/15 blur-3xl" />
        <div aria-hidden className="absolute -bottom-32 left-1/3 h-80 w-80 rounded-full bg-sky-brand-500/20 blur-3xl" />
        <div className="relative mx-auto grid max-w-7xl grid-cols-1 items-center gap-10 px-4 py-16 lg:grid-cols-[1.4fr_1fr] lg:py-24">
          <div>
            <p className="inline-flex items-center gap-2 rounded-full bg-white/10 px-3 py-1 text-xs font-semibold ring-1 ring-inset ring-white/20">
              <span className="h-1.5 w-1.5 rounded-full bg-gold-400" /> National accommodation information platform
            </p>
            <h1 className="mt-5 max-w-2xl text-4xl font-extrabold leading-[1.08] tracking-tight text-white sm:text-5xl">
              One trusted record of where guests stay in Rwanda.
            </h1>
            <p className="mt-5 max-w-xl text-base leading-relaxed text-brand-50/90">
              RAGIS connects accommodation facilities, the Rwanda National Police and the Rwanda Revenue Authority:
              facility registration, guest registration, daily reporting and authorised information exchange in one
              secure system.
            </p>
            <div className="mt-8 flex flex-wrap items-center gap-3">
              <Link href="/api/auth/login" prefetch={false}
                className="inline-flex items-center rounded-lg bg-white px-5 py-2.5 text-sm font-semibold text-brand-800 shadow-sm hover:bg-brand-50">
                Staff sign in
              </Link>
              <span className="text-sm text-brand-50/80">Guests: scan the QR code at your accommodation, no account needed.</span>
            </div>
          </div>
          <div className="hidden justify-self-center lg:block">
            <div className="relative grid place-items-center">
              <div aria-hidden className="absolute h-72 w-72 rounded-[3rem] bg-white/5 ring-1 ring-white/10" />
              <div aria-hidden className="absolute h-56 w-56 rotate-6 rounded-[2.5rem] bg-white/5 ring-1 ring-white/10" />
              <LogoSymbol size={168} className="relative drop-shadow-2xl" />
            </div>
          </div>
        </div>
        <div className="flag-rule" aria-hidden />
      </section>

      <section className="mx-auto max-w-7xl px-4 py-14">
        <h2 className="text-2xl font-bold tracking-tight">Built for each institution’s mandate</h2>
        <p className="mt-2 max-w-2xl text-ink-500">Separate portals, one platform. Access follows role, institution and jurisdiction.</p>
        <div className="mt-8 grid grid-cols-1 gap-6 md:grid-cols-3">
          {AUDIENCES.map((a) => (
            <article key={a.title} className="flex flex-col rounded-2xl border border-slate-200 bg-white p-6 shadow-sm">
              <h3 className="text-lg font-semibold">{a.title}</h3>
              <p className="mt-2 text-sm leading-relaxed text-ink-500">{a.body}</p>
              <ul className="mt-5 space-y-2 border-t border-slate-100 pt-4 text-sm">
                {a.points.map((p) => (
                  <li key={p} className="flex items-center gap-2 text-ink-700">
                    <svg viewBox="0 0 20 20" width="16" height="16" aria-hidden className="text-brand-600">
                      <path d="M5 10.5l3 3 7-7" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" />
                    </svg>
                    {p}
                  </li>
                ))}
              </ul>
            </article>
          ))}
        </div>
      </section>

      <section className="border-y border-slate-200 bg-white">
        <div className="mx-auto grid max-w-7xl grid-cols-1 gap-8 px-4 py-12 md:grid-cols-3">
          {PRINCIPLES.map((p) => (
            <div key={p.k}>
              <p className="text-sm font-bold uppercase tracking-wider text-brand-700">{p.k}</p>
              <p className="mt-2 text-sm leading-relaxed text-ink-500">{p.v}</p>
            </div>
          ))}
        </div>
      </section>
    </PublicFrame>
  );
}
