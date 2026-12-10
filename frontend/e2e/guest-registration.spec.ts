import { expect, test } from "@playwright/test";
import { signIn, signOut } from "./support/auth";

/**
 * Guest registration at reception, against the synthetic NIDA mock. Re-runnable on the same dev
 * database: a second run finds the document already registered and links the existing record.
 */
test.describe.configure({ mode: "serial" });

test("receptionist registers a guest whose identity the (synthetic) NIDA service confirms", async ({ page }) => {
  await signIn(page, "hotel.receptionist", "/hotel/guests");
  await page.getByRole("link").filter({ hasText: "RGF-DEV0001" }).click();
  await expect(page.getByRole("heading", { name: "Guests" })).toBeVisible();
  await page.getByRole("link", { name: "Register a guest" }).click();

  await page.getByLabel("Document type").selectOption("NATIONAL_ID");
  await page.getByLabel("Issuing country").selectOption("RWA");
  await page.getByLabel("Document number").fill("9990 0000 0000 0002");
  await page.getByLabel("Surname").fill("TESTPERSON");
  await page.getByLabel("Given names").fill("Synthetic Keza");
  await page.getByLabel("Date of birth").fill("1985-11-03");
  await page.getByLabel("Sex (as on the document)").selectOption("FEMALE");
  await page.getByLabel("Nationality").selectOption("RWA");
  await page.getByRole("button", { name: "Register guest" }).click();

  await expect(page.getByRole("heading", { name: "TESTPERSON, Synthetic Keza" })).toBeVisible();
  await expect(page.getByText(/Guest registered|Existing guest record linked to this facility/)).toBeVisible();
  await expect(page.getByText("••••0002").first()).toBeVisible();
  await expect(page.getByText("9990000000000002")).toHaveCount(0);
  // Synthetic verification is always labelled as such.
  await expect(page.getByText("Synthetic test data")).toBeVisible();
  await expect(page.getByText(/not an official identity verification/)).toBeVisible();

  await page.getByRole("link", { name: "All guests" }).click();
  await page.getByLabel("Name").fill("testperson");
  await page.getByRole("button", { name: "Search" }).click();
  await expect(page.getByRole("link", { name: "TESTPERSON, Synthetic Keza" })).toBeVisible();
  await signOut(page);
});

test("documents without a verification service are registered as unverified", async ({ page }) => {
  await signIn(page, "hotel.manager", "/hotel/guests");
  await page.getByRole("link").filter({ hasText: "RGF-DEV0001" }).click();
  await page.getByRole("link", { name: "Register a guest" }).click();
  await page.getByLabel("Document type").selectOption("REFUGEE_ID");
  await page.getByLabel("Issuing country").selectOption("RWA");
  await page.getByLabel("Document number").fill(`E2E${Date.now()}`);
  await page.getByLabel("Surname").fill("EXAMPLEGUEST");
  await page.getByLabel("Given names").fill("Synthetic");
  await page.getByLabel("Date of birth").fill("1994-03-08");
  await page.getByLabel("Sex (as on the document)").selectOption("UNSPECIFIED");
  await page.getByLabel("Nationality").selectOption("COD");
  await page.getByRole("button", { name: "Register guest" }).click();

  await expect(page.getByText("No identity service exists for this document type")).toBeVisible();
  await expect(page.getByText("Recorded from the document presented. Not confirmed by an identity service.")).toBeVisible();
  await expect(page.getByRole("button", { name: "Verify again" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Correct personal details" })).toBeVisible();
  await signOut(page);
});

test("guest registration is closed at a facility that is not active", async ({ page }) => {
  await signIn(page, "hotel.manager", "/hotel/guests");
  await page.getByRole("link").filter({ hasText: "RGF-DEV0002" }).click();
  await expect(page.getByText("Guest registration is closed")).toBeVisible();
  await expect(page.getByRole("link", { name: "Register a guest" })).toHaveCount(0);
  await signOut(page);
});

test("institutional users cannot open the guest pages", async ({ page }) => {
  await signIn(page, "rnp.supervisor", "/hotel/guests");
  await expect(page.getByRole("heading", { name: "Access denied" })).toBeVisible();
});
