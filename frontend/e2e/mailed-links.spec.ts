import { expect, test, type Page } from "@playwright/test";

// The pages the mailed links open. Each one shows what a single confirm call answered, so the call is stubbed here;
// auth.spec.ts covers the real link from a real mail.
const shot = (name: string) => ({ path: `e2e/screenshots/${name}.png` });

async function answer(page: Page, endpoint: string, status: number, body: object) {
  await page.route(`**${endpoint}?token=*`, (route) => route.fulfill({ status, json: body }));
}

const deadToken = { status: 400, code: "invalid_or_expired_token", message: "The token is invalid or has expired." };

test.describe("verification link", () => {
  const endpoint = "/api/v1/auth/verification/confirm";

  test("verified", async ({ page }) => {
    await answer(page, endpoint, 200, { status: "verified" });
    await page.goto("/verify-email/confirm?token=t");
    await expect(page.getByRole("heading", { name: "Email verified" })).toBeVisible();
    await expect(page.getByRole("link", { name: "Sign in" })).toHaveAttribute("href", "/login");
    await page.screenshot(shot("link-verified"));
  });

  test("already verified", async ({ page }) => {
    await answer(page, endpoint, 200, { status: "already_verified" });
    await page.goto("/verify-email/confirm?token=t");
    await expect(page.getByRole("heading", { name: "Already verified" })).toBeVisible();
  });

  test("dead link offers a new one", async ({ page }) => {
    await answer(page, endpoint, 400, deadToken);
    await page.goto("/verify-email/confirm?token=t");
    await expect(page.getByRole("heading", { name: "This link no longer works" })).toBeVisible();
    await expect(page.getByRole("button", { name: "Send a new link" })).toBeVisible();
    await page.screenshot(shot("link-invalid"));
  });

  test("no token counts as a dead link", async ({ page }) => {
    await page.goto("/verify-email/confirm");
    await expect(page.getByRole("heading", { name: "This link no longer works" })).toBeVisible();
  });

  test("an outage offers a retry", async ({ page }) => {
    await answer(page, endpoint, 503, { status: 503, code: "service_unavailable", message: "down" });
    await page.goto("/verify-email/confirm?token=t");
    await expect(page.getByRole("heading", { name: "Could not check the link" })).toBeVisible();
    await answer(page, endpoint, 200, { status: "verified" });
    await page.getByRole("button", { name: "Try again" }).click();
    await expect(page.getByRole("heading", { name: "Email verified" })).toBeVisible();
  });
});

test.describe("email-change link", () => {
  const endpoint = "/api/v1/users/email-change/confirm";

  test("confirmed", async ({ page }) => {
    await answer(page, endpoint, 200, { status: "confirmed" });
    await page.goto("/email-change/confirm?token=t");
    await expect(page.getByRole("heading", { name: "Email changed" })).toBeVisible();
    await page.screenshot(shot("link-email-changed"));
  });

  test("already confirmed", async ({ page }) => {
    await answer(page, endpoint, 200, { status: "already_confirmed" });
    await page.goto("/email-change/confirm?token=t");
    await expect(page.getByRole("heading", { name: "Already confirmed" })).toBeVisible();
  });

  test("dead link leaves the address as it was", async ({ page }) => {
    await answer(page, endpoint, 400, deadToken);
    await page.goto("/email-change/confirm?token=t");
    await expect(page.getByRole("heading", { name: "This link no longer works" })).toBeVisible();
    await expect(page.getByText("Your email stays as it was.")).toBeVisible();
  });
});
