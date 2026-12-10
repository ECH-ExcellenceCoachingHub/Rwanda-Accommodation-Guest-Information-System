import { describe, expect, it } from "vitest";
import { safeReturnTo } from "./oidc";

describe("safeReturnTo (open-redirect protection)", () => {
  it.each(["/hotel", "/rnp/facilities?status=ACTIVE", "/admin/audit"])("keeps local path %s", (path) => {
    expect(safeReturnTo(path)).toBe(path);
  });

  it.each([
    null, undefined, "", "https://evil.example", "//evil.example/x", "/\\evil.example", "javascript:alert(1)", "hotel",
  ])("falls back to / for %s", (value) => {
    expect(safeReturnTo(value)).toBe("/");
  });
});
