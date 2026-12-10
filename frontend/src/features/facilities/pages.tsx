import { PageHeader } from "@/components/ui/Layout";
import type { Portal } from "@/server/auth";
import { requireUser } from "@/server/auth";
import { FacilityDetail } from "./FacilityDetail";
import { FacilityFilters, FacilityTable } from "./FacilityList";
import { parseSearch } from "./search";
import { getDistricts, searchFacilities } from "./data";

type SearchParams = Promise<Record<string, string | string[] | undefined>>;

export async function RegistryListPage({ portal, title, description, searchParams }: {
  portal: Portal;
  title: string;
  description: string;
  searchParams: SearchParams;
}) {
  const basePath = `/${portal}/facilities`;
  await requireUser(portal, basePath);
  const search = parseSearch(await searchParams);
  const [page, districts] = await Promise.all([searchFacilities(search), getDistricts()]);
  return (
    <>
      <PageHeader title={title} description={description} />
      <FacilityFilters basePath={basePath} search={search} districts={districts} showProvince={portal !== "hotel"} />
      <FacilityTable page={page} basePath={basePath} search={search} />
    </>
  );
}

const NOTICES: Record<string, string> = {
  registered: "Facility registered. It is now pending verification.",
  updated: "Facility profile updated.",
  licenceVerified: "Licence decision recorded: verified.",
  licenceRejected: "Licence decision recorded: rejected. The facility manager can submit a corrected licence.",
};

export async function RegistryDetailPage({ portal, params, searchParams }: {
  portal: Portal;
  params: Promise<{ id: string }>;
  searchParams: SearchParams;
}) {
  const { id } = await params;
  const user = await requireUser(portal, `/${portal}/facilities/${id}`);
  const query = await searchParams;
  const notice = Object.keys(NOTICES).find((k) => query[k] === "1");
  return (
    <FacilityDetail facilityId={id} portal={portal} user={user} basePath={`/${portal}/facilities`}
      notice={notice ? NOTICES[notice] : undefined} />
  );
}
