import { defineConfig, devices } from "@playwright/test";

/**
 * End-to-end tests against the LOCAL development stack only: the web app on :3000, the RAGIS API,
 * Keycloak with the synthetic realm and Redis (see README "Local development"). Logins use the
 * synthetic users and the real Keycloak browser flow (password + TOTP); nothing is mocked.
 *
 * Tests run serially: Keycloak rejects a TOTP code that was already used, and the flows build on
 * each other (a licence submitted by the hotel is then verified by RNP).
 */
export default defineConfig({
  testDir: "./e2e",
  fullyParallel: false,
  workers: 1,
  retries: 0,
  timeout: 120_000,
  // The dev server compiles routes on first visit, which can take several seconds.
  expect: { timeout: 20_000 },
  reporter: [["list"]],
  use: {
    baseURL: process.env.E2E_BASE_URL ?? "http://localhost:3000",
    trace: "retain-on-failure",
  },
  projects: [{ name: "chromium", use: { ...devices["Desktop Chrome"] } }],
});
