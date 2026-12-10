import { Card, DescriptionList, PageHeader } from "@/components/ui/Layout";
import { Alert, EmptyState } from "@/components/ui/Feedback";
import { LinkButton } from "@/components/ui/Button";
import { StatusBadge } from "@/components/ui/Badge";
import { Table, Td } from "@/components/ui/Table";
import { formatDate, formatDateTime, humanize } from "@/lib/format";
import { transitionsFor } from "@/lib/facility-status";
import type { Portal } from "@/server/auth";
import type { SessionUser } from "@/server/session";
import { getFacility, getLicenses, getStaff, getStatusHistory } from "./data";
import { LicenseDecisionForm, SubmitLicenseForm } from "./LicenseForms";
import { AssignStaffForm, RevokeStaffButton, StatusChangeForm } from "./StatusAndStaffForms";

type Props = {
  facilityId: string;
  portal: Portal;
  user: SessionUser;
  basePath: string;
  notice?: string;
};

/**
 * Facility detail shared by all portals. Which actions are offered depends on the user's role;
 * whether they succeed is decided by the API (assignment, jurisdiction, verifier configuration).
 */
export async function FacilityDetail({ facilityId, portal, user, basePath, notice }: Props) {
  const [facility, licenses, history, staff] = await Promise.all([
    getFacility(facilityId),
    getLicenses(facilityId),
    getStatusHistory(facilityId),
    portal === "hotel" || portal === "admin" ? getStaff(facilityId) : Promise.resolve(null),
  ]);
  const isManager = portal === "hotel" && user.roles.includes("HOTEL_MANAGER");
  const isVerifier = portal === "rnp" && user.roles.includes("RNP_SUPERVISOR");
  const targets = transitionsFor(facility.status, isVerifier, isManager);
  const editable = isManager && facility.status !== "CLOSED";

  return (
    <div className="space-y-6">
      <PageHeader
        title={facility.name ?? "Facility"}
        description={`${facility.facilityCode} · ${facility.categoryName ?? ""}`}
        actions={
          <>
            <StatusBadge status={facility.status} />
            {portal === "hotel" && <LinkButton variant="secondary" href={`${basePath}/${facilityId}/stays`}>Front desk</LinkButton>}
            {portal === "hotel" && <LinkButton variant="secondary" href={`${basePath}/${facilityId}/guests`}>Guests</LinkButton>}
            {portal === "hotel" && <LinkButton variant="secondary" href={`${basePath}/${facilityId}/rooms`}>Rooms</LinkButton>}
            {editable && <LinkButton variant="secondary" href={`${basePath}/${facilityId}/edit`}>Edit profile</LinkButton>}
          </>
        }
      />
      {notice && <Alert tone="success">{notice}</Alert>}
      {facility.status === "PENDING_VERIFICATION" && portal === "hotel" && (
        <Alert tone="info" title="Awaiting verification">
          Guest registration becomes available once the verification authority activates this facility.
          Submit a valid operating licence below to start verification.
        </Alert>
      )}

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <Card title="Profile" className="lg:col-span-2">
          <DescriptionList
            items={[
              { label: "Business", value: <>{facility.business?.legalName}<span className="block font-mono text-xs text-slate-500">TIN {facility.business?.tin}</span></> },
              { label: "Location", value: <>{facility.address?.sector}, {facility.address?.districtName}<span className="block text-xs text-slate-500">{facility.address?.provinceName}</span></> },
              { label: "Street address", value: facility.address?.streetAddress },
              { label: "Coordinates", value: facility.location ? `${facility.location.latitude}, ${facility.location.longitude}` : "Not provided" },
              { label: "Rooms / beds", value: `${facility.declaredRoomCount} rooms · ${facility.declaredBedCapacity} beds (declared)` },
              { label: "Manager on site", value: <>{facility.manager?.name}<span className="block text-xs text-slate-500">{facility.manager?.phone}{facility.manager?.email ? ` · ${facility.manager.email}` : ""}</span></> },
              { label: "Registered", value: formatDateTime(facility.createdAt) },
              { label: "Last updated", value: formatDateTime(facility.updatedAt) },
            ]}
          />
        </Card>

        <Card title="Status">
          {targets.length > 0 ? (
            <StatusChangeForm facilityId={facilityId} targets={targets} />
          ) : (
            <p className="text-sm text-slate-600">
              Current status: <StatusBadge status={facility.status} />
              <span className="mt-2 block text-xs">No status changes are available to you.</span>
            </p>
          )}
        </Card>
      </div>

      <Card title="Operating licences">
        {licenses.length === 0 ? (
          <EmptyState title="No licences submitted">
            {isManager ? "Submit the facility's operating licence for verification." : "The facility has not submitted a licence yet."}
          </EmptyState>
        ) : (
          <ul className="divide-y divide-slate-100">
            {licenses.map((l) => (
              <li key={l.id} className="py-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <p className="text-sm font-medium text-slate-900">{humanize(l.licenseType)} · <span className="font-mono">{l.licenseNumber}</span></p>
                    <p className="text-xs text-slate-600">
                      {l.issuingAuthority} · issued {formatDate(l.issuedOn)} · {l.expiresOn ? `expires ${formatDate(l.expiresOn)}` : "no expiry"}
                    </p>
                    {l.verificationNote && <p className="mt-1 text-xs text-slate-600">Note: {l.verificationNote}</p>}
                  </div>
                  <div className="flex items-center gap-2">
                    <StatusBadge status={l.verificationStatus} />
                    {l.verificationStatus === "VERIFIED" && !l.currentlyValid && <span className="text-xs text-red-700">Not currently valid</span>}
                  </div>
                </div>
                {isVerifier && l.verificationStatus === "PENDING_VERIFICATION" && l.id && (
                  <LicenseDecisionForm facilityId={facilityId} licenseId={l.id} />
                )}
              </li>
            ))}
          </ul>
        )}
        {isManager && facility.status !== "CLOSED" && (
          <details className="mt-4 rounded-md border border-slate-200 p-4">
            <summary className="cursor-pointer text-sm font-medium text-navy-700">Submit a licence</summary>
            <div className="mt-4"><SubmitLicenseForm facilityId={facilityId} /></div>
          </details>
        )}
      </Card>

      {staff && (
        <Card title="Staff with access">
          {staff.length === 0 ? (
            <EmptyState title="No staff assigned" />
          ) : (
            <Table caption="Facility staff" head={["Name", "Role", "Since", "Status", ""]}>
              {staff.map((s) => (
                <tr key={s.id}>
                  <Td>{s.displayName}<span className="block font-mono text-xs text-slate-500">{s.userSubject}</span></Td>
                  <Td>{humanize(s.facilityRole)}</Td>
                  <Td>{formatDateTime(s.grantedAt)}</Td>
                  <Td>{s.active ? "Active" : `Revoked ${formatDateTime(s.revokedAt)}`}</Td>
                  <Td className="text-right">
                    {s.active && s.id && <RevokeStaffButton facilityId={facilityId} assignmentId={s.id} name={s.displayName ?? ""} />}
                  </Td>
                </tr>
              ))}
            </Table>
          )}
          <details className="mt-4 rounded-md border border-slate-200 p-4">
            <summary className="cursor-pointer text-sm font-medium text-navy-700">Assign a staff member</summary>
            <div className="mt-4"><AssignStaffForm facilityId={facilityId} /></div>
          </details>
        </Card>
      )}

      <Card title="Status history">
        <ol className="space-y-3">
          {history.map((h) => (
            <li key={h.id} className="border-l-2 border-brand-200 pl-3">
              <p className="text-sm text-slate-900">
                {h.fromStatus ? <>{humanize(h.fromStatus)} → </> : null}<strong>{humanize(h.toStatus)}</strong>
              </p>
              <p className="text-xs text-slate-600">{formatDateTime(h.changedAt)}{h.changedByInstitution ? ` · ${h.changedByInstitution}` : ""}</p>
              <p className="text-sm text-slate-700">{h.reason}</p>
            </li>
          ))}
        </ol>
      </Card>
    </div>
  );
}
