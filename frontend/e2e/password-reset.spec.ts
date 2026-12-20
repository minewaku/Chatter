import { expect, test } from "@playwright/test";
import { mailedToken, signedInUser, signIn } from "./support/auth";

const shot = (name: string) => ({ path: `e2e/screenshots/${name}.png` });

test("a forgotten password is replaced through the mailed link", async ({ page, browser }) => {
  const user = await signedInUser(page);

  const context = await browser.newContext();
  const other = await context.newPage();
  await other.goto("/login");
  await other.getByRole("link", { name: "Forgot password?" }).click();
  await other.getByLabel("Email").fill(user.email);
  await other.getByRole("button", { name: "Send reset link" }).click();
  await expect(other.getByRole("status")).toContainText("a link is on its way");
  await other.screenshot(shot("forgot-password"));

  const link = `/reset-password?token=${encodeURIComponent(await mailedToken(page.request, user.email, "reset-password"))}`;
  await other.goto(link);
  await other.getByLabel("New password", { exact: true }).fill("N3w-password!");
  await other.getByLabel("Repeat new password").fill("different");
  await other.getByRole("button", { name: "Set new password" }).click();
  await expect(other.getByText("The passwords do not match")).toBeVisible();
  await other.screenshot(shot("reset-password"));
  await other.getByLabel("Repeat new password").fill("N3w-password!");
  await other.getByRole("button", { name: "Set new password" }).click();
  await expect(other.getByRole("heading", { name: "Password changed" })).toBeVisible();

  // The session that was open elsewhere is over.
  await page.reload();
  await expect(page).toHaveURL(/\/login$/);

  await signIn(other, user);
  await expect(other.getByRole("alert")).toContainText("Wrong email or password");
  await signIn(other, { ...user, password: "N3w-password!" });
  await expect(other.getByRole("navigation", { name: "Guilds" })).toBeVisible();

  // The link works once, and opens for someone who is signed in too.
  await other.goto(link);
  await other.getByLabel("New password", { exact: true }).fill("N3w-password!");
  await other.getByLabel("Repeat new password").fill("N3w-password!");
  await other.getByRole("button", { name: "Set new password" }).click();
  await expect(other.getByRole("heading", { name: "This link no longer works" })).toBeVisible();
  await other.screenshot(shot("reset-link-dead"));
  await context.close();
});

test("a reset page without a token offers a new link", async ({ page }) => {
  await page.goto("/reset-password");
  await expect(page.getByRole("heading", { name: "This link no longer works" })).toBeVisible();
  await page.getByRole("link", { name: "Get a new link" }).click();
  await expect(page).toHaveURL(/\/forgot-password$/);
});
