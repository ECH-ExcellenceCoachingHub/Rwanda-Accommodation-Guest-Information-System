import { describe, expect, it } from "vitest";
import { parseSearch } from "./search";

describe("parseSearch", () => {
  it("accepts well-formed filters", () => {
    expect(parseSearch({ q: " lodge ", status: "ACTIVE", districtCode: "13", provinceCode: "1", page: "2" })).toEqual({
      q: "lodge", status: "ACTIVE", districtCode: "13", provinceCode: "1", page: 2,
    });
  });

  it("drops malformed or unknown values instead of forwarding them", () => {
    expect(parseSearch({ status: "DELETED", districtCode: "13; DROP", provinceCode: "12", page: "-1", q: "   " })).toEqual({
      q: undefined, status: undefined, districtCode: undefined, provinceCode: undefined, page: 0,
    });
  });

  it("ignores repeated parameters and bounds the free-text query", () => {
    const parsed = parseSearch({ status: ["ACTIVE", "CLOSED"], q: "x".repeat(500), page: "1.5" });
    expect(parsed.status).toBeUndefined();
    expect(parsed.q).toHaveLength(100);
    expect(parsed.page).toBe(0);
  });
});
