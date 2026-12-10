import { expect, test } from "@playwright/test";
import { signIn, signOut } from "./support/auth";

/**
 * Daily reporting at RGF-DEV0001: reception reviews and submits yesterday's figures (or finds them
 * already submitted on a re-run), and the RNP supervisor sees the facility's reporting status.
 */
test.describe.configure({ mode: "serial" });

const FACILITY = "/hotel/facilities/0190c000-0000-7000-8000-000000000201";

function yesterdayInKigali(): string {
  const now = new Date(Date.now() + 2 * 3600_000 - 86_400_000);
  return now.toISOString().slice(0, 10);
}

test("reception reviews and submits yesterday's report", async ({ page }) => {
  const day = yesterdayInKigali();
  await signIn(page, "hotel.receptionist", `${FACILITY}/reports`);
  await expect(page.getByRole("heading", { name: "Daily reports" })).toBeVisible();
  await page.goto(`${FACILITY}/reports/${day}`);
  await expect(page.getByRole("table", { name: "Report figures" })).toBeVisible();
  await expect(page.getByRole("cell", { name: /Room-nights/ })).toBeVisible();
  const submit = page.getByRole("button", { name: /I reviewed these figures/ });
  if (await submit.count() > 0) {
    await submit.click();
    await expect(page.getByText("Report submitted.")).toBeVisible();
  }
  await expect(page.getByRole("table", { name: "Revisions" })).toBeVisible();
  await expect(page.getByRole("button", { name: /I reviewed these figures/ })).toHaveCount(0);
  await signOut(page);
});

test("RNP sees the facility's reporting compliance and submitted figures", async ({ page }) => {
  await signIn(page, "rnp.supervisor", "/rnp/reporting");
  await expect(page.getByRole("heading", { name: "Reporting compliance" })).toBeVisible();
  await page.getByRole("link", { name: "Synthetic Test Hotel Kigali" }).click();
  await expect(page.getByRole("heading", { name: "Submitted daily reports" })).toBeVisible();
  await expect(page.getByRole("table", { name: "Submitted figures by day" })).toBeVisible();
  await expect(page.getByText("TESTPERSON")).toHaveCount(0); // counts only, no guest data
  await signOut(page);
});

test("hotel users cannot open the RNP compliance view", async ({ page }) => {
  await signIn(page, "hotel.manager", "/rnp/reporting");
  await expect(page.getByRole("heading", { name: "Access denied" })).toBeVisible();
});
