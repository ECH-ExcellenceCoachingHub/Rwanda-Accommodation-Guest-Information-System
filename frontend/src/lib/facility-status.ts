/**
 * Mirror of the backend lifecycle, used only to offer sensible choices in the UI. The API remains
 * the authority and rejects anything not permitted.
 */
export const VERIFIER_TRANSITIONS: Record<string, string[]> = {
  PENDING_VERIFICATION: ["ACTIVE", "REJECTED"],
  ACTIVE: ["SUSPENDED", "CLOSED"],
  SUSPENDED: ["ACTIVE", "CLOSED"],
  REJECTED: [],
  CLOSED: [],
};

export const MANAGER_TRANSITIONS: Record<string, string[]> = {
  REJECTED: ["PENDING_VERIFICATION"],
};

export function transitionsFor(status: string | undefined, verifier: boolean, manager: boolean): string[] {
  if (!status) return [];
  return [
    ...(verifier ? VERIFIER_TRANSITIONS[status] ?? [] : []),
    ...(manager ? MANAGER_TRANSITIONS[status] ?? [] : []),
  ];
}
