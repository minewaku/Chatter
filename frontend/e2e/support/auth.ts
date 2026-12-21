import { expect, type APIRequestContext, type Page } from "@playwright/test";

// Needs the stack running with identity-access sending mail to Mailpit (see identity-access README, "Mailpit").
const MAILPIT = process.env.MAILPIT_URL ?? "http://localhost:8025";

export type TestUser = { email: string; username: string; password: string };

export function newUser(): TestUser {
  const id = `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 6)}`;
  return { email: `e2e-${id}@example.test`, username: `e2e_${id}`, password: "Passw0rd!e2e" };
}

export const verificationToken = (request: APIRequestContext, email: string) =>
  mailedToken(request, email, "verify-email/confirm");

/** Waits for the newest mail to `email` to hold a link to `path` and returns the token from it. */
export async function mailedToken(request: APIRequestContext, email: string, path: string): Promise<string> {
  let token: string | undefined;
  await expect
    .poll(
      async () => {
        const search = await request.get(`${MAILPIT}/api/v1/search`, { params: { query: `to:"${email}"` } });
        const id = (await search.json()).messages?.[0]?.ID as string | undefined;
        if (!id) return undefined;
        const message = await (await request.get(`${MAILPIT}/api/v1/message/${id}`)).json();
        token = new RegExp(`${path}\\?token=([\\w.~%-]+)`).exec(`${message.Text}\n${message.HTML}`)?.[1];
        return token;
      },
      { message: `mail with a ${path} link to ${email}`, timeout: 20_000 },
    )
    .toBeTruthy();
  return decodeURIComponent(token!);
}

export async function register(page: Page, user: TestUser) {
  await page.goto("/register");
  await page.getByLabel("Email").fill(user.email);
  await page.getByLabel("Username").fill(user.username);
  await page.getByLabel("Birthday").fill("1995-05-05");
  await page.getByLabel("Password", { exact: true }).fill(user.password);
  await page.getByRole("button", { name: "Register" }).click();
  // Registration hashes the password and queues mail; a cold service can take several seconds.
  await expect(page).toHaveURL(/\/verify-email$/, { timeout: 20_000 });
}

export async function signIn(page: Page, user: TestUser) {
  await page.goto("/login");
  await page.getByLabel("Email").fill(user.email);
  await page.getByLabel("Password", { exact: true }).fill(user.password);
  await page.getByRole("button", { name: "Sign in" }).click();
}

/** A fresh verified user, signed in on `page`. */
export async function signedInUser(page: Page): Promise<TestUser> {
  const user = newUser();
  await register(page, user);
  const token = await verificationToken(page.request, user.email);
  const confirmed = await page.request.get(`/api/v1/auth/verification/confirm?token=${encodeURIComponent(token)}`);
  expect(confirmed.ok()).toBe(true);
  await signIn(page, user);
  await expect(page.getByRole("navigation", { name: "Guilds" })).toBeVisible();
  return user;
}
