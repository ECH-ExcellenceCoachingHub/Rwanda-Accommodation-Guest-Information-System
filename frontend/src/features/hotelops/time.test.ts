import { describe, expect, it } from "vitest";
import { addDays, isoToKigaliLocal, kigaliLocalToIso, kigaliNowLocal, kigaliToday } from "./time";

describe("Kigali time helpers", () => {
  it("converts reception wall-clock time to UTC", () => {
    expect(kigaliLocalToIso("2026-12-07T14:30")).toBe("2026-12-07T12:30:00.000Z");
    expect(kigaliLocalToIso("2026-12-07T01:15")).toBe("2026-12-06T23:15:00.000Z");
  });

  it("rejects malformed or impossible times", () => {
    expect(kigaliLocalToIso("07/12/2026 14:30")).toBeNull();
    expect(kigaliLocalToIso("2026-02-30T10:00")).toBeNull();
    expect(kigaliLocalToIso("2026-12-07T25:00")).toBeNull();
    expect(kigaliLocalToIso("")).toBeNull();
  });

  it("uses the Kigali calendar date near midnight UTC", () => {
    const lateUtc = new Date("2026-12-07T23:30:00Z"); // 01:30 on 8 Dec in Kigali
    expect(kigaliToday(lateUtc)).toBe("2026-12-08");
    expect(kigaliNowLocal(lateUtc)).toBe("2026-12-08T01:30");
  });

  it("round-trips stored instants through the Kigali wall clock", () => {
    expect(isoToKigaliLocal("2026-12-06T23:15:00Z")).toBe("2026-12-07T01:15");
    expect(kigaliLocalToIso(isoToKigaliLocal("2026-12-07T12:30:00Z"))).toBe("2026-12-07T12:30:00.000Z");
    expect(isoToKigaliLocal(undefined)).toBe("");
    expect(isoToKigaliLocal("not a date")).toBe("");
  });

  it("adds days across month ends", () => {
    expect(addDays("2026-12-31", 1)).toBe("2027-01-01");
    expect(addDays("2026-03-01", -1)).toBe("2026-02-28");
  });
});
