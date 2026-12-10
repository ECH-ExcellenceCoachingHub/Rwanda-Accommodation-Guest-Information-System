import Link from "next/link";
import { Button, LinkButton } from "@/components/ui/Button";
import { SelectField, TextField } from "@/components/ui/Field";
import { EmptyState } from "@/components/ui/Feedback";
import { Pagination, Table, Td } from "@/components/ui/Table";
import { StatusBadge } from "@/components/ui/Badge";
import { humanize } from "@/lib/format";
import { FACILITY_STATUSES, provincesOf, type DistrictView, type FacilityPage, type FacilitySearch } from "./data";

export function FacilityFilters({ basePath, search, districts, showProvince }: {
  basePath: string;
  search: FacilitySearch;
  districts: DistrictView[];
  showProvince: boolean;
}) {
  return (
    <form method="get" action={basePath} className="mb-4 grid grid-cols-1 gap-3 rounded-lg border border-slate-200 bg-white p-4 sm:grid-cols-2 lg:grid-cols-5">
      <div className="lg:col-span-2">
        <TextField label="Name or facility ID" name="q" defaultValue={search.q} placeholder="e.g. RGF-0000012" />
      </div>
      <SelectField label="Status" name="status" defaultValue={search.status ?? ""}>
        <option value="">Any status</option>
        {FACILITY_STATUSES.map((s) => <option key={s} value={s}>{humanize(s)}</option>)}
      </SelectField>
      {showProvince && (
        <SelectField label="Province" name="provinceCode" defaultValue={search.provinceCode ?? ""}>
          <option value="">Any province</option>
          {provincesOf(districts).map((p) => <option key={p.code} value={p.code}>{p.name}</option>)}
        </SelectField>
      )}
      <SelectField label="District" name="districtCode" defaultValue={search.districtCode ?? ""}>
        <option value="">Any district</option>
        {districts.map((d) => <option key={d.code} value={d.code}>{d.name}</option>)}
      </SelectField>
      <div className="flex items-end gap-2 sm:col-span-2 lg:col-span-5">
        <Button type="submit">Search</Button>
        <LinkButton href={basePath} variant="ghost">Clear</LinkButton>
      </div>
    </form>
  );
}

export function FacilityTable({ page, basePath, search }: { page: FacilityPage; basePath: string; search: FacilitySearch }) {
  const items = page.items ?? [];
  if (items.length === 0) {
    return (
      <EmptyState title="No facilities found">
        No facilities within your access scope match these filters.
      </EmptyState>
    );
  }
  const hrefFor = (p: number) => {
    const params = new URLSearchParams();
    for (const [k, v] of Object.entries(search)) if (v !== undefined && v !== "" && k !== "page") params.set(k, String(v));
    params.set("page", String(p));
    return `${basePath}?${params}`;
  };
  return (
    <>
      <Table caption="Accommodation facilities" head={["Facility", "Category", "Location", "Rooms", "Status"]}>
        {items.map((f) => (
          <tr key={f.id} className="hover:bg-slate-50">
            <Td>
              <Link href={`${basePath}/${f.id}`} className="font-medium text-navy-700 hover:underline">{f.name}</Link>
              <span className="block font-mono text-xs text-slate-500">{f.facilityCode}</span>
            </Td>
            <Td>{f.categoryName}</Td>
            <Td>
              {f.address?.districtName}
              <span className="block text-xs text-slate-500">{f.address?.sector}, {f.address?.provinceName}</span>
            </Td>
            <Td className="tabular-nums">{f.declaredRoomCount}</Td>
            <Td><StatusBadge status={f.status} /></Td>
          </tr>
        ))}
      </Table>
      <Pagination page={page.page ?? 0} totalPages={page.totalPages ?? 1} totalItems={page.totalItems ?? 0} hrefFor={hrefFor} />
    </>
  );
}
