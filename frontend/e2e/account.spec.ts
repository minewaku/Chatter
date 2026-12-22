import { expect, test, type Page } from "@playwright/test";
import { signIn, signedInUser } from "./support/auth";

const shot = (name: string) => ({ path: `e2e/screenshots/${name}.png` });

async function openAccount(page: Page) {
  await page.getByRole("button", { name: "Settings" }).click();
  const dialog = page.getByRole("dialog", { name: "Settings" });
  await dialog.getByRole("tab", { name: "Account" }).click();
  return dialog;
}

test("sessions: this device is marked, other sessions are signed out with the password", async ({ browser, page }) => {
  const user = await signedInUser(page);

  // a second sign-in elsewhere
  const otherContext = await browser.newContext();
  const other = await otherContext.newPage();
  await signIn(other, user);
  await expect(other.getByRole("navigation", { name: "Guilds" })).toBeVisible();

  const dialog = await openAccount(page);
  await expect(dialog.getByText(user.email)).toBeVisible();
  await expect(dialog.getByTestId("account-session")).toHaveCount(2);
  await expect(dialog.getByTestId("account-session").first()).toContainText("This device");
  await page.screenshot(shot("account"));

  await dialog.getByRole("button", { name: "Sign out all other sessions" }).click();
  const confirm = page.getByRole("alertdialog", { name: "Sign out everywhere else?" });
  await confirm.getByLabel("Current password").fill("Wrong0pass!");
  await confirm.getByRole("button", { name: "Sign out others" }).click();
  await expect(confirm.getByText("That is not your current password.")).toBeVisible();
  await confirm.getByLabel("Current password").fill(user.password);
  await confirm.getByRole("button", { name: "Sign out others" }).click();
  await expect(confirm).toHaveCount(0);
  await expect(page.getByTestId("toaster")).toContainText("1 session signed out");
  await expect(dialog.getByTestId("account-session")).toHaveCount(1);

  // the other device loses its session at its next refresh
  await other.reload();
  await expect(other).toHaveURL(/\/login$/);
  await otherContext.close();
});

test("sessions: a long device name is cut off, the list never scrolls sideways", async ({ page }) => {
  await signedInUser(page);
  const longName = "Mozilla/5.0 (X11; Linux x86_64) ".repeat(8).trim();
  await page.route("**/sessions", async (route) => {
    if (route.request().method() !== "GET") return route.fallback();
    const response = await route.fetch();
    const [session] = await response.json();
    await route.fulfill({
      response,
      json: [
        { ...session, deviceInfo: longName },
        { ...session, sessionId: "00000000-0000-0000-0000-000000000000", deviceInfo: longName },
      ],
    });
  });

  const dialog = await openAccount(page);
  const rows = dialog.getByTestId("account-session");
  await expect(rows).toHaveCount(2);
  await rows.last().scrollIntoViewIfNeeded();
  await page.screenshot(shot("account-long-session"));
  const list = dialog.getByRole("list").filter({ has: page.getByTestId("account-session") });
  expect(await list.evaluate((el) => el.scrollWidth - el.clientWidth)).toBe(0);
  await expect(rows.first().getByText("This device")).toBeInViewport({ ratio: 1 });
  await expect(rows.last().getByRole("button", { name: "Sign out" })).toBeInViewport({ ratio: 1 });
});

test("username and email change requests", async ({ page }) => {
  const user = await signedInUser(page);
  const dialog = await openAccount(page);

  await dialog.getByLabel("New username").fill("bad..name");
  await dialog.getByRole("button", { name: "Change", exact: true }).click();
  await expect(dialog.getByText("No two dots in a row")).toBeVisible();
  await dialog.getByLabel("New username").fill(`${user.username}_x`);
  await dialog.getByRole("button", { name: "Change", exact: true }).click();
  await expect(page.getByTestId("toaster")).toContainText("Username changed");

  const newEmail = user.email.replace("e2e-", "e2e-new-");
  await dialog.getByLabel("New email").fill(newEmail);
  await dialog.getByLabel("Current password").first().fill(user.password);
  await dialog.getByRole("button", { name: "Send confirmation link" }).click();
  await expect(dialog.getByText(`We sent a confirmation link to ${newEmail}.`)).toBeVisible();
});

test("changing the password signs out; the new one signs in", async ({ page }) => {
  const user = await signedInUser(page);
  const dialog = await openAccount(page);
  const newPassword = "N3wPassw0rd!e2e";

  const section = dialog.locator("section", { has: page.getByRole("heading", { name: "Password" }) });
  await section.getByLabel("Current password").fill(user.password);
  await section.getByLabel("New password", { exact: true }).fill(newPassword);
  await section.getByLabel("Repeat new password").fill(newPassword.toLowerCase());
  await section.getByRole("button", { name: "Change password" }).click();
  await expect(section.getByText("The passwords do not match")).toBeVisible();
  await section.getByLabel("Repeat new password").fill(newPassword);
  await section.getByRole("button", { name: "Change password" }).click();
  await expect(page).toHaveURL(/\/login$/);

  await signIn(page, { ...user, password: newPassword });
  await expect(page.getByRole("navigation", { name: "Guilds" })).toBeVisible();
});

test("closing the account signs out for good", async ({ page }) => {
  const user = await signedInUser(page);
  const dialog = await openAccount(page);
  await dialog.getByRole("button", { name: "Close account" }).click();
  const confirm = page.getByRole("alertdialog", { name: "Close your account?" });
  await confirm.getByLabel("Current password").fill(user.password);
  await confirm.getByRole("button", { name: "Close account" }).click();
  await expect(page).toHaveURL(/\/login$/);

  await signIn(page, user);
  await expect(page.getByRole("alert")).toBeVisible();
  await expect(page).toHaveURL(/\/login$/);
});
