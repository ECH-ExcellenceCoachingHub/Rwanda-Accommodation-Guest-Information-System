import { describe, expect, it } from "vitest";
import { isActive, PORTAL_NAV } from "./navigation";

const hotel = (label: string) => PORTAL_NAV.hotel.find((i) => i.label === label)!;
const current = (path: string) => PORTAL_NAV.hotel.filter((i) => isActive(i, path)).map((i) => i.label);

describe("portal navigation highlighting", () => {
  it("highlights exactly one hotel item per page", () => {
    expect(current("/hotel")).toEqual(["Dashboard"]);
    expect(current("/hotel/front-desk")).toEqual(["Front desk"]);
    expect(current("/hotel/facilities/abc/stays")).toEqual(["Front desk"]);
    expect(current("/hotel/facilities/abc/stays/s1")).toEqual(["Front desk"]);
    expect(current("/hotel/facilities/abc/rooms")).toEqual(["Front desk"]);
    expect(current("/hotel/facilities/abc/guests/g1")).toEqual(["Guests"]);
    expect(current("/hotel/guests")).toEqual(["Guests"]);
    expect(current("/hotel/facilities/abc/arrivals/x")).toEqual(["Guests"]);
    expect(current("/hotel/facilities/abc/qr")).toEqual(["Guests"]);
    expect(current("/hotel/facilities/abc/reports")).toEqual(["Front desk"]);
    expect(current("/hotel/facilities")).toEqual(["My facilities"]);
    expect(current("/hotel/facilities/abc")).toEqual(["My facilities"]);
    expect(current("/hotel/facilities/abc/edit")).toEqual(["My facilities"]);
  });

  it("does not treat a shared prefix as a parent", () => {
    expect(isActive(hotel("Guests"), "/hotel/guestsfoo")).toBe(false);
    expect(isActive({ href: "/rnp/facilities", label: "x" }, "/rnp/facilities-old")).toBe(false);
  });
});
