import { defineConfig, devices } from "@playwright/test";

// The README screenshots and the realtime GIF (`npm run screenshots`). Needs the stack running, like the e2e tests;
// it seeds its own demo users and guilds and writes to ../docs/screenshots/.
export default defineConfig({
  testDir: "e2e/showcase",
  reporter: [["list"]],
  timeout: 10 * 60_000,
  use: {
    ...devices["Desktop Chrome"],
    baseURL: "http://localhost:5100",
    viewport: { width: 1440, height: 900 },
  },
  webServer: { command: "npm run dev", url: "http://localhost:5100", reuseExistingServer: true },
});
