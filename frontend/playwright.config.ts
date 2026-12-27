import { defineConfig, devices } from "@playwright/test";

// One fixed desktop viewport so screenshots are comparable between runs; phone.spec.ts sets its own.
export default defineConfig({
  testDir: "e2e",
  // the README screenshots run on their own: npm run screenshots
  testIgnore: "showcase/**",
  fullyParallel: true,
  reporter: [["list"]],
  use: {
    ...devices["Desktop Chrome"],
    baseURL: "http://localhost:5100",
    viewport: { width: 1440, height: 900 },
    trace: "retain-on-failure",
  },
  webServer: { command: "npm run dev", url: "http://localhost:5100", reuseExistingServer: true },
});
