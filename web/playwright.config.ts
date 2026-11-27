import { defineConfig, devices } from "@playwright/test";

const baseURL = process.env.E2E_BASE_URL ?? "http://localhost:4174";
// Set E2E_MOCK=1 (the e2e:mock script does) to build the mock bundle and serve it on :4174.
const mock = process.env.E2E_MOCK === "1";
// Optional: point at an already-installed Chromium instead of running `npx playwright install chromium`.
const executablePath = process.env.PW_CHROMIUM_PATH || undefined;
// Optional Firefox project, only when PW_FIREFOX_PATH points at a Playwright Firefox build.
const firefoxPath = process.env.PW_FIREFOX_PATH || undefined;

export default defineConfig({
  testDir: "./e2e",
  timeout: 60_000,
  expect: { timeout: 10_000 },
  fullyParallel: false,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? "github" : "list",
  use: {
    baseURL,
    trace: "retain-on-failure",
    launchOptions: { executablePath, args: executablePath ? ["--no-sandbox"] : [] },
  },
  projects: [
    { name: "desktop", use: { ...devices["Desktop Chrome"], viewport: { width: 1440, height: 900 } } },
    { name: "mobile", use: { ...devices["Pixel 7"] } },
    ...(firefoxPath
      ? [
          {
            name: "firefox",
            use: {
              ...devices["Desktop Firefox"],
              viewport: { width: 1440, height: 900 },
              launchOptions: { executablePath: firefoxPath },
            },
          },
        ]
      : []),
  ],
  webServer: mock
    ? {
        command: "npm run build:mock && npm run preview:mock -- --strictPort",
        url: baseURL,
        reuseExistingServer: !process.env.CI,
        timeout: 120_000,
      }
    : undefined,
});
