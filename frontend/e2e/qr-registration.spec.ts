import { expect, test } from "@playwright/test";
import { signIn, signOut } from "./support/auth";

/**
 * QR self-registration at RGF-DEV0001: the manager's QR code, a guest on a phone (no account) and
 * reception accepting the submission after checking the document. Re-runnable: the QR is created
 * once and reused, and every run submits a new synthetic refugee ID.
 */
test.describe.configure({ mode: "serial" });

const FACILITY = "/hotel/facilities/0190c000-0000-7000-8000-000000000201";
let qrUrl = "";
let reference = "";
const surname = `QRGUEST${Date.now().toString().slice(-6)}`;

test("manager shows the facility's QR code", async ({ page }) => {
  await signIn(page, "hotel.manager", `${FACILITY}/qr`);
  await expect(page.getByRole("heading", { name: "Registration QR code" })).toBeVisible();
  if (await page.getByText("No active QR code").count() > 0) {
    await page.getByRole("button", { name: "Create QR code" }).click();
    await expect(page.getByText("New QR code created.")).toBeVisible();
  }
  await expect(page.getByRole("img", { name: /QR code opening guest registration/ })).toBeVisible();
  qrUrl = (await page.locator("p.font-mono").first().textContent())?.trim() ?? "";
  expect(qrUrl).toMatch(/\/register\/[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+$/);
  await signOut(page);
});

test("a guest registers on their phone without an account", async ({ browser }) => {
  const phone = await browser.newContext({ viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true });
  const page = await phone.newPage();
  await page.goto(qrUrl);
  await expect(page.getByRole("heading", { name: "Guest registration" })).toBeVisible();
  await expect(page.getByRole("heading", { name: "Privacy notice" })).toBeVisible();
  await page.getByLabel(/I have read the privacy notice/).check();
  await page.getByRole("button", { name: "Start registration" }).click();
  await expect(page.getByRole("heading", { name: "Synthetic Test Hotel Kigali" })).toBeVisible();

  await page.getByLabel("Document type").selectOption("REFUGEE_ID");
  await page.getByLabel("Issuing country").selectOption("RWA");
  await page.getByLabel("Document number").fill(`QR${Date.now()}`);
  await page.getByLabel("Surname").fill(surname);
  await page.getByLabel("Given names").fill("Synthetic");
  await page.getByLabel("Date of birth").fill("1993-04-21");
  await page.getByLabel("Sex (as on the document)").selectOption("FEMALE");
  await page.getByLabel("Nationality").selectOption("BDI");
  await page.getByRole("button", { name: "Review details" }).click();
  await expect(page.getByText("Check your details")).toBeVisible();
  await expect(page.getByText(surname)).toBeVisible();
  await page.getByRole("button", { name: "Send to reception" }).click();

  await expect(page.getByRole("heading", { name: "Details received" })).toBeVisible();
  reference = (await page.locator("p.font-mono").textContent())?.trim() ?? "";
  expect(reference).toMatch(/^RG-[A-Z0-9]{8}$/);
  await phone.close();
});

test("reception checks the document and registers the guest", async ({ page }) => {
  await signIn(page, "hotel.receptionist", `${FACILITY}/arrivals`);
  await page.getByRole("link", { name: reference }).click();
  await expect(page.getByRole("heading", { name: `Online arrival ${reference}` })).toBeVisible();
  await expect(page.getByLabel("Surname")).toHaveValue(surname);
  await page.getByRole("button", { name: /I checked the document/ }).click();
  await expect(page.getByRole("heading", { name: `${surname}, Synthetic` })).toBeVisible();
  await expect(page.getByText("Guest registered")).toBeVisible();

  await page.goto(`${FACILITY}/arrivals?status=ACCEPTED`);
  await expect(page.getByText(reference)).toBeVisible();
  await signOut(page);
});

test("an invalid QR code identifies nothing", async ({ page }) => {
  await page.goto("/register/AAAAAAAAAAAAAAAAAAAAAA.BBBBBBBBBBBBBBBBBBBBBB");
  await page.getByLabel(/I have read the privacy notice/).check();
  await page.getByRole("button", { name: "Start registration" }).click();
  await expect(page.getByText("This QR code is not valid any more.")).toBeVisible();
  await page.goto("/register/not-a-token");
  await expect(page.getByText("This QR code is not valid")).toBeVisible();
});
