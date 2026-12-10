import { expect, test } from "@playwright/test";
import { signIn, signOut } from "./support/auth";

/**
 * Facility registry across portals, using the synthetic development seed (RGF-DEV0001 in Gasabo,
 * ACTIVE; RGF-DEV0002 in Musanze, PENDING_VERIFICATION). Every assertion exercises the real API
 * authorization: the UI only renders what the API returned.
 */
test.describe.configure({ mode: "serial" });

const licenceNumber = `E2E-${Date.now()}`;
let gasaboFacilityPath = "";
let musanzeFacilityId = "";

test("anonymous visitors are sent to the identity provider", async ({ page }) => {
  await page.goto("/hotel/facilities");
  await expect(page).toHaveURL(/\/realms\/ragis\/protocol\/openid-connect\/auth/);
});

test("hotel manager sees assigned facilities and submits a licence", async ({ page }) => {
  await signIn(page, "hotel.manager", "/hotel/facilities");
  await expect(page).toHaveURL(/\/hotel\/facilities/);
  await expect(page.getByText("RGF-DEV0001")).toBeVisible();
  await expect(page.getByText("RGF-DEV0002")).toBeVisible();

  const musanzeLink = page.getByRole("row").filter({ hasText: "RGF-DEV0002" }).getByRole("link");
  musanzeFacilityId = (await musanzeLink.getAttribute("href"))!.split("/").pop()!;

  await page.getByRole("row").filter({ hasText: "RGF-DEV0001" }).getByRole("link").click();
  await expect(page.getByRole("heading", { name: "Operating licences" })).toBeVisible();
  gasaboFacilityPath = new URL(page.url()).pathname.replace(/^\/hotel/, "");

  await page.getByText("Submit a licence").click();
  await page.getByLabel("Licence number").fill(licenceNumber);
  await page.getByLabel("Issuing authority").fill("Rwanda Development Board (synthetic)");
  await page.getByLabel("Issued on").fill("2026-01-15");
  await page.getByLabel("Expires on").fill("2027-01-14");
  await page.getByRole("button", { name: "Submit licence" }).click();
  await expect(page.getByText("Licence submitted for verification.")).toBeVisible();
  await expect(page.getByText(licenceNumber)).toBeVisible();

  // Another institution's portal is refused, whatever the URL.
  await page.goto("/rnp");
  await expect(page.getByRole("heading", { name: "Access denied" })).toBeVisible();
  await page.goto("/hotel");
  await signOut(page);
});

test("RNP officer only sees facilities in their district", async ({ page }) => {
  await signIn(page, "rnp.officer", "/rnp/facilities");
  await expect(page.getByText("RGF-DEV0001")).toBeVisible();
  await expect(page.getByText("RGF-DEV0002")).toHaveCount(0);

  // Out-of-jurisdiction facility is indistinguishable from a missing one.
  expect(musanzeFacilityId).not.toBe("");
  await page.goto(`/rnp/facilities/${musanzeFacilityId}`);
  await expect(page.getByRole("heading", { name: "Not found" })).toBeVisible();
  await page.goto("/rnp");
  await signOut(page);
});

test("RNP supervisor verifies the submitted licence", async ({ page }) => {
  expect(gasaboFacilityPath).not.toBe("");
  await signIn(page, "rnp.supervisor", `/rnp${gasaboFacilityPath}`);
  const entry = page.getByRole("listitem").filter({ hasText: licenceNumber });
  await entry.getByLabel("Decision").selectOption("VERIFIED");
  await entry.getByLabel("Note").fill("Checked against the synthetic licence register (e2e).");
  await entry.getByRole("button", { name: "Record decision" }).click();
  await expect(page.getByText("Licence decision recorded: verified.")).toBeVisible();
  // Once decided, the licence leaves the pending queue: the form is replaced by the outcome.
  const decided = page.getByRole("listitem").filter({ hasText: licenceNumber });
  await expect(decided.getByText("Verified", { exact: true })).toBeVisible();
  await expect(decided.getByRole("button", { name: "Record decision" })).toHaveCount(0);
  await signOut(page);
});

test("security auditor reads the audit trail, including the denied access", async ({ page }) => {
  await signIn(page, "security.auditor", "/admin/audit?outcome=DENIED");
  await expect(page.getByRole("heading", { name: "Audit log" })).toBeVisible();
  await expect(page.getByRole("cell", { name: "Denied" }).first()).toBeVisible();
  await signOut(page);
});

test("platform admin cannot read the audit log", async ({ page }) => {
  await signIn(page, "platform.admin", "/admin/audit");
  await expect(page.getByText("The audit log is available to security auditors only.")).toBeVisible();
  await expect(page.getByRole("link", { name: "Audit log" })).toHaveCount(0);
  await signOut(page);
});
