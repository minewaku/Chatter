import { expect, test } from "@playwright/test";
import { newUser, register, signIn, verificationToken } from "./support/auth";

const shot = (name: string) => ({ path: `e2e/screenshots/${name}.png` });

test("signed-out users are sent to sign-in", async ({ page }) => {
  await page.goto("/channels/@me");
  await expect(page).toHaveURL(/\/login$/);
});

test("register, verify, sign in, reload keeps the session, sign out", async ({ page }) => {
  const user = newUser();

  await register(page, user);
  await expect(page.getByText(`We sent a link to ${user.email}`)).toBeVisible();
  await page.screenshot(shot("verify-email"));

  // An unverified account cannot sign in yet.
  await signIn(page, user);
  await expect(page.getByRole("alert")).toContainText("not verified");

  const token = await verificationToken(page.request, user.email);
  await page.goto(`/verify-email/confirm?token=${encodeURIComponent(token)}`);
  await expect(page.getByRole("heading", { name: "Email verified" })).toBeVisible();
  await page.screenshot(shot("link-verified"));
  await page.reload();
  await expect(page.getByRole("heading", { name: "Already verified" })).toBeVisible();

  await signIn(page, user);
  await expect(page).toHaveURL(/\/channels\/@me$/);
  await expect(page.getByRole("navigation", { name: "Guilds" })).toBeVisible();

  await page.reload();
  await expect(page).toHaveURL(/\/channels\/@me$/);
  await expect(page.getByRole("button", { name: "Sign out" })).toBeVisible();
  await page.screenshot(shot("signed-in"));

  await page.getByRole("button", { name: "Sign out" }).click();
  await expect(page).toHaveURL(/\/login$/);
  await page.reload();
  await expect(page).toHaveURL(/\/login$/);
});

test("register shows field errors before calling the server", async ({ page }) => {
  await page.goto("/register");
  await page.getByLabel("Email").fill("not-an-email");
  await page.getByLabel("Password", { exact: true }).fill("short");
  await page.getByRole("button", { name: "Register" }).click();
  await expect(page.getByText("Enter a valid email address")).toBeVisible();
  await expect(page.getByText("At least 8 characters")).toBeVisible();
  await page.screenshot(shot("register-errors"));
});
