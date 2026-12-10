import Link from "next/link";
import { StatTile } from "@/components/ui/Layout";
import { humanize } from "@/lib/format";
import { FACILITY_STATUSES, getStatusCounts } from "./data";

/** Facility counts by status within the user's scope, linking to the filtered registry. */
export async function RegistryOverview({ basePath, scopeLabel }: { basePath: string; scopeLabel: string }) {
  const counts = await getStatusCounts();
  return (
    <section aria-labelledby="registry-overview">
      <h2 id="registry-overview" className="mb-3 text-sm font-semibold text-navy-900">
        Accommodation facilities · {scopeLabel}
      </h2>
      <div className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-6">
        <StatTile label="Total" value={counts.total ?? 0} />
        {FACILITY_STATUSES.map((s) => (
          <Link key={s} href={`${basePath}?status=${s}`} className="rounded-lg hover:ring-2 hover:ring-brand-100">
            <StatTile label={humanize(s)} value={counts.byStatus?.[s] ?? 0} />
          </Link>
        ))}
      </div>
    </section>
  );
}
