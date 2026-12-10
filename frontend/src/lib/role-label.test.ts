import { describe, expect, it } from "vitest";
import { roleLabel } from "./format";

describe("roleLabel", () => {
  it("keeps institution acronyms upper case", () => {
    expect(roleLabel("RRA_ANALYST")).toBe("RRA analyst");
    expect(roleLabel("RNP_SUPERVISOR")).toBe("RNP supervisor");
    expect(roleLabel("HOTEL_MANAGER")).toBe("Hotel manager");
    expect(roleLabel("SECURITY_AUDITOR")).toBe("Security auditor");
  });
});
