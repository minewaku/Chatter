import { expect, test } from "@playwright/test";
import { signedInUser } from "./support/auth";

// Smoke test of the app shell for a signed-in user. Screenshots land in e2e/screenshots/ (git-ignored) for review at
// phase ends.
const shot = (name: string) => ({ path: `e2e/screenshots/${name}.png` });

test("root opens the home page inside the app shell", async ({ page }) => {
  await signedInUser(page);
  await page.goto("/");
  await expect(page).toHaveURL(/\/channels\/@me$/);
  await expect(page.getByRole("button", { name: "Create a guild" })).toBeVisible();
  await expect(page.getByText("Got an invite?")).toBeVisible();
  await page.screenshot(shot("home"));
});

test("a guild the user is not in shows a way back home", async ({ page }) => {
  await signedInUser(page);
  await page.goto("/channels/1/2");
  await expect(page.getByText("This guild is not available")).toBeVisible();
  await page.getByRole("link", { name: "Back home" }).click();
  await expect(page).toHaveURL(/\/channels\/@me$/);
});

test("sign-in and register link to each other", async ({ page }) => {
  await page.goto("/login");
  await page.screenshot(shot("login"));
  await page.getByRole("link", { name: "Register" }).click();
  await expect(page.getByRole("button", { name: "Register" })).toBeVisible();
  await page.screenshot(shot("register"));
});
