import { describe, expect, it } from "vitest";
import { transitionsFor } from "./facility-status";

describe("transitionsFor", () => {
  it("offers verification decisions only to verifiers", () => {
    expect(transitionsFor("PENDING_VERIFICATION", true, false)).toEqual(["ACTIVE", "REJECTED"]);
    expect(transitionsFor("PENDING_VERIFICATION", false, true)).toEqual([]);
  });

  it("lets a manager resubmit a rejected facility", () => {
    expect(transitionsFor("REJECTED", false, true)).toEqual(["PENDING_VERIFICATION"]);
    expect(transitionsFor("REJECTED", true, false)).toEqual([]);
  });

  it("offers nothing for terminal, unknown or missing statuses", () => {
    expect(transitionsFor("CLOSED", true, true)).toEqual([]);
    expect(transitionsFor("SOMETHING_ELSE", true, true)).toEqual([]);
    expect(transitionsFor(undefined, true, true)).toEqual([]);
  });
});
