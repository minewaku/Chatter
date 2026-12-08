import { defineConfig, devices } from "@playwright/test";

// Desktop only, one fixed viewport so screenshots are comparable between runs.
export default defineConfig({
  testDir: "e2e",
  fullyParallel: true,
  reporter: [["list"]],
  use: {
    ...devices["Desktop Chrome"],
    baseURL: "http://localhost:5173",
    viewport: { width: 1440, height: 900 },
    trace: "retain-on-failure",
  },
  webServer: { command: "npm run dev", url: "http://localhost:5173", reuseExistingServer: true },
});
