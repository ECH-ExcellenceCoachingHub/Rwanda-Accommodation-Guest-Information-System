import { expect, test } from "@playwright/test";
import { signIn, signOut } from "./support/auth";

/**
 * RRA tax intelligence on the synthetic dev data: figures by source with the illustrative
 * declaration label, then a review proposed by the analyst and confirmed by the supervisor.
 * Re-runnable: an open review for the month is reused.
 */
test.describe.configure({ mode: "serial" });

let reviewPath = "";

test("the analyst sees figures by source and opens a review", async ({ page }) => {
  await signIn(page, "rra.analyst", "/rra/tax");
  await expect(page.getByRole("heading", { name: "Tax intelligence" })).toBeVisible();
  await expect(page.getByText("Synthetic test data")).toBeVisible();
  await expect(page.getByText(/no tax liability is calculated/)).toBeVisible();
  await page.getByRole("link", { name: /SYNTHETIC Hospitality Holdings/ }).click();
  await expect(page.getByRole("list", { name: "Monthly room-nights by source" })).toBeVisible();

  const table = page.getByRole("table", { name: "Indicators by month" });
  const firstRow = table.getByRole("row").nth(1);
  if (await firstRow.getByRole("link", { name: "Open review" }).count() > 0) {
    await firstRow.getByRole("link", { name: "Open review" }).click();
  } else {
    await firstRow.getByRole("button", { name: "Open review" }).click();
    await expect(page.getByText("Review opened.")).toBeVisible();
  }
  reviewPath = new URL(page.url()).pathname;
  if (await page.getByLabel("Proposed outcome").count() > 0) {
    await page.getByLabel("Proposed outcome").selectOption("NO_ISSUE");
    await page.getByLabel("Justification").fill("Reported and derived room-nights match (synthetic e2e).");
    await page.getByRole("button", { name: "Propose outcome" }).click();
    await expect(page.getByText("Outcome proposed.")).toBeVisible();
  }
  await expect(page.getByLabel("Confirmed outcome")).toHaveCount(0); // analysts cannot confirm
  await signOut(page);
});

test("an RRA supervisor confirms the outcome as a verified finding", async ({ page }) => {
  await signIn(page, "rra.supervisor", reviewPath);
  await page.getByLabel("Confirmed outcome").selectOption("NO_ISSUE");
  await page.getByLabel("Decision note").fill("Confirmed after reviewing the facility's records (synthetic e2e).");
  await page.getByRole("button", { name: "Confirm outcome" }).click();
  await expect(page.getByText("This is now a verified finding.")).toBeVisible();
  await expect(page.getByText("No issue (verified)")).toBeVisible();
  await signOut(page);
});

test("RNP users cannot open tax intelligence", async ({ page }) => {
  await signIn(page, "rnp.supervisor", "/rra/tax");
  await expect(page.getByRole("heading", { name: "Access denied" })).toBeVisible();
});
