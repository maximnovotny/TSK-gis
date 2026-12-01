import { defineConfig, devices } from "@playwright/test";

/**
 * End-to-end tests run against a real backend (fresh seeded SQLite) and a
 * production build of the frontend. Start: `npm run test:e2e`.
 */
export default defineConfig({
  testDir: "./e2e",
  timeout: 45_000,
  expect: { timeout: 10_000 },
  fullyParallel: false,
  workers: 1,
  retries: process.env.CI ? 1 : 0,
  reporter: [["list"]],
  use: {
    baseURL: "http://127.0.0.1:3100",
    trace: "off",
    locale: "cs-CZ",
    timezoneId: "Europe/Prague",
  },
  projects: [
    { name: "desktop", use: { ...devices["Desktop Chrome"], viewport: { width: 1366, height: 900 } }, testIgnore: /mobile\.spec/ },
    { name: "mobile", use: { ...devices["iPhone 13"], browserName: "chromium" }, testMatch: /mobile\.spec/ },
  ],
  webServer: [
    {
      command: "bash e2e/start-backend.sh",
      url: "http://127.0.0.1:8100/api/health",
      timeout: 120_000,
      reuseExistingServer: false,
      stdout: "ignore",
    },
    {
      command: "bash e2e/start-frontend.sh",
      url: "http://127.0.0.1:3100/api/health",
      timeout: 300_000,
      reuseExistingServer: false,
      stdout: "ignore",
    },
  ],
});
