import { expect, test } from "@playwright/test";

// Smoke test of the static shell. Screenshots land in e2e/screenshots/ (git-ignored) for review at phase ends.
const shot = (name: string) => ({ path: `e2e/screenshots/${name}.png` });

test("root opens the home page inside the app shell", async ({ page }) => {
  await page.goto("/");
  await expect(page).toHaveURL(/\/channels\/@me$/);
  await expect(page.getByRole("navigation", { name: "Guilds" })).toBeVisible();
  await expect(page.getByText("Pick a guild to start chatting")).toBeVisible();
  await page.screenshot(shot("home"));
});

test("a channel route shows channels, messages and members columns", async ({ page }) => {
  await page.goto("/channels/1/2");
  await expect(page.getByPlaceholder("Message")).toBeVisible();
  await expect(page.getByText("Members")).toBeVisible();
  await page.screenshot(shot("channel"));
});

test("sign-in and register link to each other", async ({ page }) => {
  await page.goto("/login");
  await page.screenshot(shot("login"));
  await page.getByRole("link", { name: "Register" }).click();
  await expect(page.getByRole("button", { name: "Register" })).toBeVisible();
  await page.screenshot(shot("register"));
});
