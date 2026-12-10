import { expect, test } from "@playwright/test";
import { signIn, signOut } from "./support/auth";

/**
 * Institutional information exchange with the synthetic realm: an RNP officer asks for a guest's
 * stay history, an RNP supervisor approves, the officer opens the (logged) data, and the security
 * auditor sees the request without the data. Re-runnable: every run creates a new request.
 */
test.describe.configure({ mode: "serial" });

let requestPath = "";
const purpose = `Synthetic e2e enquiry ${Date.now()}: verify the stays of a guest named in a test report.`;

test("an RNP officer requests a guest's stay history", async ({ page }) => {
  await signIn(page, "rnp.officer", "/rnp/requests/new");
  await page.getByLabel("What do you need?").selectOption("GUEST_STAY_HISTORY");
  await page.getByLabel("Document type").selectOption("NATIONAL_ID");
  await page.getByLabel("Issuing country (ISO code)").fill("RWA");
  await page.getByLabel("Document number").fill("9990000000000002");
  await page.getByLabel("Purpose").fill(purpose);
  await page.getByLabel("Legal basis or reference").fill("Case RNP-E2E-001 (synthetic)");
  await page.getByRole("button", { name: "Submit for review" }).click();
  await expect(page.getByText("Request submitted for review.")).toBeVisible();
  await expect(page.getByText("••••0002")).toBeVisible();
  await expect(page.getByText("9990000000000002")).toHaveCount(0);
  requestPath = new URL(page.url()).pathname;
  await signOut(page);
});

test("an RNP supervisor with jurisdiction approves it", async ({ page }) => {
  await signIn(page, "rnp.supervisor", requestPath);
  await expect(page.getByText(purpose)).toBeVisible();
  await page.getByLabel("Approve").check();
  await page.getByRole("button", { name: "Record decision" }).click();
  await expect(page.getByText("Decision recorded.")).toBeVisible();
  await expect(page.getByRole("table", { name: "Decisions" }).getByText("Approved")).toBeVisible();
  await expect(page.getByRole("link", { name: "Open approved data" })).toHaveCount(0); // only the requester
  await signOut(page);
});

test("the officer opens the approved data, and the access is logged", async ({ page }) => {
  await signIn(page, "rnp.officer", requestPath);
  await page.getByRole("link", { name: "Open approved data" }).click();
  await expect(page.getByText("This access was logged.")).toBeVisible();
  await expect(page.getByText("TESTPERSON, Synthetic Keza")).toBeVisible();
  await page.goto(requestPath);
  await expect(page.getByRole("table", { name: "Data access log" }).getByRole("row")).not.toHaveCount(1);
  await signOut(page);
});

test("the security auditor sees the request but not the data", async ({ page }) => {
  await signIn(page, "security.auditor", "/admin/requests");
  await expect(page.getByRole("heading", { name: "Information requests" })).toBeVisible();
  const reference = requestPath.split("/").pop()!;
  await page.goto(`/admin/requests/${reference}`);
  await expect(page.getByText(purpose)).toBeVisible();
  await expect(page.getByRole("link", { name: "Open approved data" })).toHaveCount(0);
  await expect(page.getByText("TESTPERSON")).toHaveCount(0);
  await signOut(page);
});

test("RRA can only ask for facility stay records", async ({ page }) => {
  await signIn(page, "rra.analyst", "/rra/requests/new");
  const options = await page.getByLabel("What do you need?").locator("option").allTextContents();
  expect(options).toEqual(["Facility stay records"]);
  await page.getByLabel("Facility ID").fill("RGF-DEV0001");
  await page.getByLabel("Purpose").fill(purpose);
  await page.getByLabel("Legal basis or reference").fill("Audit TA-E2E-01 (synthetic)");
  await page.getByRole("button", { name: "Submit for review" }).click();
  await expect(page.getByText("Request submitted for review.")).toBeVisible();
  await signOut(page);
});
