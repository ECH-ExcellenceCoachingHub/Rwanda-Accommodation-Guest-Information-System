import { expect, type Page, test } from "@playwright/test";
import { signIn, signOut, type SyntheticUser } from "./support/auth";

/**
 * Rooms and stays at RGF-DEV0001. Re-runnable on the same dev database: the rooms are created once
 * and reused, and every run registers fresh synthetic guests (refugee IDs, which have no
 * verification service) so earlier stays never get in the way.
 */
test.describe.configure({ mode: "serial" });

const FACILITY = "RGF-DEV0001";

async function openFacility(page: Page, user: SyntheticUser, section: "Front desk" | "Rooms") {
  await signIn(page, user, "/hotel/front-desk");
  await page.getByRole("link").filter({ hasText: FACILITY }).click();
  await expect(page.getByRole("heading", { name: "Front desk" })).toBeVisible();
  if (section === "Rooms") {
    await page.getByRole("navigation", { name: "Facility sections" }).getByRole("link", { name: "Rooms" }).click();
    await expect(page.getByRole("heading", { name: "Rooms", level: 1 })).toBeVisible();
  }
}

async function registerSyntheticGuest(page: Page, surname: string): Promise<void> {
  await page.getByRole("navigation", { name: "Facility sections" }).getByRole("link", { name: "Guests" }).click();
  await page.getByRole("link", { name: "Register a guest" }).click();
  await page.getByLabel("Document type").selectOption("REFUGEE_ID");
  await page.getByLabel("Issuing country").selectOption("RWA");
  await page.getByLabel("Document number").fill(`E2E${Date.now()}`);
  await page.getByLabel("Surname").fill(surname);
  await page.getByLabel("Given names").fill("Synthetic");
  await page.getByLabel("Date of birth").fill("1990-06-15");
  await page.getByLabel("Sex (as on the document)").selectOption("UNSPECIFIED");
  await page.getByLabel("Nationality").selectOption("BDI");
  await page.getByRole("button", { name: "Register guest" }).click();
  await expect(page.getByRole("heading", { name: `${surname}, Synthetic` })).toBeVisible();
}

async function chooseRoom(page: Page, roomNumber: string) {
  const select = page.getByLabel("Room", { exact: true });
  const value = await select.locator("option", { hasText: new RegExp(`^${roomNumber} ·`) }).getAttribute("value");
  expect(value, `room ${roomNumber} should be offered`).toBeTruthy();
  await select.selectOption(value!);
}

test("manager sets up rooms (once) within the declared room count", async ({ page }) => {
  await openFacility(page, "hotel.manager", "Rooms");
  await expect(page.getByText(/of 40 declared/)).toBeVisible();
  const categories = page.getByRole("table", { name: "Room categories" });
  if (await categories.getByRole("cell", { name: "E2E Standard", exact: true }).count() === 0) {
    await page.getByLabel("Name", { exact: true }).fill("E2E Standard");
    await page.getByLabel("Guests per room").fill("4");
    await page.getByRole("button", { name: "Add category" }).click();
    await expect(page.getByText("Room category added.")).toBeVisible();
  }
  for (const number of ["E2E-1", "E2E-2"]) {
    if (await page.getByRole("table", { name: "Rooms", exact: true }).getByRole("cell", { name: number, exact: true }).count() > 0) continue;
    await page.getByLabel("Room number").fill(number);
    await page.getByLabel("Category").selectOption({ label: "E2E Standard (4 guests)" });
    await page.getByRole("button", { name: "Add room" }).click();
    await expect(page.getByText(`Room ${number} added.`)).toBeVisible();
  }
  // Duplicate numbers are refused with a message on the field.
  await page.getByLabel("Room number").fill("e2e-1");
  await page.getByLabel("Category").selectOption({ label: "E2E Standard (4 guests)" });
  await page.getByRole("button", { name: "Add room" }).click();
  await expect(page.locator("#roomNumber-error")).toHaveText("A room with this number already exists.");
  await signOut(page);
});

test("receptionist checks a guest in, moves them and checks them out", async ({ page }) => {
  await openFacility(page, "hotel.receptionist", "Front desk");
  await registerSyntheticGuest(page, "FRONTDESKGUEST");

  await page.getByRole("link", { name: "Check in", exact: true }).click();
  await expect(page.getByRole("heading", { name: "Check in a guest" })).toBeVisible();
  await expect(page.getByText("Identity not verified")).toBeVisible();
  await chooseRoom(page, "E2E-1");
  await page.getByLabel("Purpose of stay").selectOption("BUSINESS");
  await page.getByRole("button", { name: "Check in" }).click();

  await expect(page.getByText("Guest checked in.")).toBeVisible();
  await expect(page.getByRole("heading", { name: "FRONTDESKGUEST, Synthetic" })).toBeVisible();
  await expect(page.getByText("In house").first()).toBeVisible();

  // Room change keeps the history.
  await chooseRoom(page, "E2E-2");
  await page.getByLabel("Reason for the move").fill("Guest asked for a quieter room");
  await page.getByRole("button", { name: "Move guest" }).click();
  await expect(page.getByText("Moved to room E2E-2.")).toBeVisible();
  const history = page.getByRole("table", { name: "Rooms during this stay" });
  await expect(history.getByRole("row")).toHaveCount(3); // header + 2 assignments
  await expect(history.getByText("Guest asked for a quieter room")).toBeVisible();

  // Receptionists cannot void.
  await expect(page.getByRole("heading", { name: "Void (manager)" })).toHaveCount(0);

  await page.getByRole("button", { name: "Check out" }).click();
  await expect(page.getByText("Guest checked out.")).toBeVisible();
  await expect(page.getByText("Checked out", { exact: true }).first()).toBeVisible();
  await expect(page.getByRole("button", { name: "Check out" })).toHaveCount(0);

  await page.getByRole("link", { name: "Front desk", exact: true }).last().click();
  await page.getByRole("link", { name: "Checked out", exact: true }).click();
  await expect(page).toHaveURL(/status=CHECKED_OUT/); // the list must have switched before picking a stay
  await expect(page.getByRole("link", { name: "FRONTDESKGUEST, Synthetic" }).first()).toBeVisible();
  await signOut(page);
});

test("manager corrects a mistyped arrival time; the previous value is kept", async ({ page }) => {
  await openFacility(page, "hotel.manager", "Front desk");
  await page.getByRole("link", { name: "Checked out", exact: true }).click();
  await expect(page).toHaveURL(/status=CHECKED_OUT/); // the list must have switched before picking a stay
  await page.getByRole("link", { name: "FRONTDESKGUEST, Synthetic" }).first().click();
  await expect(page.getByText("Checked out", { exact: true }).first()).toBeVisible();
  const arrival = page.getByLabel("Check-in time");
  const shown = await arrival.inputValue(); // Kigali wall clock, e.g. 2026-12-07T16:36
  const earlier = new Date(Date.parse(`${shown}:00Z`) - 3600_000).toISOString().slice(0, 16);
  await arrival.fill(earlier);
  await page.getByLabel("Reason for the correction").fill("Guest arrived an hour earlier (e2e)");
  await page.getByRole("button", { name: "Save correction" }).click();
  await expect(page.getByText("Times corrected. The previous values are kept below.")).toBeVisible();
  const corrections = page.getByRole("table", { name: "Corrections of recorded times" });
  await expect(corrections.getByText("Guest arrived an hour earlier (e2e)")).toBeVisible();
  await expect(page.getByText("(late entry)").first()).toBeVisible();
  await signOut(page);
});

test("manager edits a room category", async ({ page }) => {
  await openFacility(page, "hotel.manager", "Rooms");
  const editor = page.locator("details", { hasText: "Edit E2E Standard" });
  await editor.getByText("Edit E2E Standard").click();
  const description = `Synthetic e2e rooms, checked ${Date.now()}`;
  await editor.getByLabel("Description").fill(description);
  await editor.getByRole("button", { name: "Save category" }).click();
  await expect(page.getByText("Category E2E Standard saved.")).toBeVisible();
  await expect(page.getByRole("table", { name: "Room categories" }).getByText(description)).toBeVisible();
  await signOut(page);
});

test("manager voids a check-in recorded in error; the record is kept", async ({ page }) => {
  await openFacility(page, "hotel.manager", "Front desk");
  await registerSyntheticGuest(page, "VOIDEDGUEST");
  await page.getByRole("link", { name: "Check in", exact: true }).click();
  await chooseRoom(page, "E2E-1");
  await page.getByLabel("Purpose of stay").selectOption("TOURISM");
  await page.getByRole("button", { name: "Check in" }).click();
  await expect(page.getByText("Guest checked in.")).toBeVisible();

  await page.getByLabel("Reason for voiding").fill("Checked in the wrong guest by mistake");
  await page.getByRole("button", { name: "Void this stay" }).click();
  await expect(page.getByText("Stay voided. The record is kept for audit.")).toBeVisible();
  await expect(page.getByText("Checked in the wrong guest by mistake")).toBeVisible();
  await signOut(page);
});

test("check-in is closed at a facility that is not active", async ({ page }) => {
  await signIn(page, "hotel.manager", "/hotel/front-desk");
  await page.getByRole("link").filter({ hasText: "RGF-DEV0002" }).click();
  await expect(page.getByText("Check-in is closed")).toBeVisible();
  await expect(page.getByRole("link", { name: "Check in a guest" })).toHaveCount(0);
  await signOut(page);
});
