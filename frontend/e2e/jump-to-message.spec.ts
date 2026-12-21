import { type APIRequestContext, expect, type Page, test } from "@playwright/test";
import { signedInUser } from "./support/auth";

const shot = (name: string) => ({ path: `e2e/screenshots/${name}.png` });

/** Sends straight to the API, as the same user on another device. Answers the new message's id. */
function poster(request: APIRequestContext, token: string, channelId: string) {
  return async (content: string, replyTo?: string): Promise<string> => {
    const response = await request.post(`/api/v1/channels/${channelId}/messages`, {
      headers: { Authorization: `Bearer ${token}` },
      data: { content, replyTo, nonce: crypto.randomUUID() },
    });
    expect(response.ok()).toBe(true);
    return ((await response.json()) as { messageId: string }).messageId;
  };
}

/** True when the message with exactly this text is inside the message list's visible area. */
const inView = (page: Page, text: string) =>
  page.getByTestId("message-list").evaluate((list, wanted) => {
    const box = list.getBoundingClientRect();
    const message = Array.from(list.querySelectorAll("[data-testid=message]")).find((m) =>
      m.getAttribute("aria-label")?.endsWith(`: ${wanted}`),
    );
    if (!message) return false;
    const r = message.getBoundingClientRect();
    return r.bottom > box.top && r.top < box.bottom;
  }, text);

test("a reply jumps to an original several pages back, and back to the present", async ({ page, request }) => {
  test.setTimeout(120_000);
  const user = await signedInUser(page);
  await page.getByRole("button", { name: "Add a guild" }).click();
  await page.getByLabel("Guild name").fill(`Jump ${Date.now().toString(36)}`);
  await page.getByRole("button", { name: "Create guild" }).click();
  await expect(page.getByTestId("channel-title")).toHaveText("general");
  const channelId = new URL(page.url()).pathname.split("/").at(-1)!;

  const signedIn = await request.post("/api/v1/auth/authenticate", {
    data: { email: user.email, password: user.password },
  });
  expect(signedIn.ok()).toBe(true);
  const { accessToken } = (await signedIn.json()) as { accessToken: string };
  const post = poster(request, accessToken, channelId);

  const original = await post("The original, far back");
  for (let i = 1; i <= 130; i++) await post(`Filler ${i}`);
  await post("A reply to the start", original);

  // a fresh load holds only the newest page
  await page.reload();
  const reply = page.getByTestId("message").filter({ hasText: "A reply to the start" });
  await expect(reply).toBeVisible({ timeout: 15_000 });
  await expect(page.getByRole("article", { name: /: The original, far back$/ })).toHaveCount(0);

  await reply.getByRole("button", { name: /replying to/ }).click();
  await expect.poll(() => inView(page, "The original, far back")).toBe(true);
  const jumpBack = page.getByRole("button", { name: /Jump to present/ });
  await expect(jumpBack).toHaveText(/Viewing older messages/);
  await page.screenshot(shot("jump-to-original"));

  // a message sent meanwhile is not added below the old ones; the bar says new ones came
  await post("Sent while away");
  await expect(jumpBack).toHaveText(/New messages/);
  await expect(page.getByRole("article", { name: /: Sent while away$/ })).toHaveCount(0);
  await page.screenshot(shot("jump-new-messages"));

  // scrolling down loads newer pages and keeps what was in view in place
  const list = page.getByTestId("message-list");
  await list.evaluate((el) => (el.scrollTop = 0));
  await expect(page.getByTestId("message").filter({ hasText: "Filler 60" })).toHaveCount(1);
  await expect.poll(() => inView(page, "The original, far back")).toBe(false);

  await jumpBack.click();
  await expect(jumpBack).toHaveCount(0);
  await expect.poll(() => inView(page, "Sent while away")).toBe(true);
  await expect(page.getByRole("article", { name: /: The original, far back$/ })).toHaveCount(0);
});

test("scrolling down from an old message reaches the present on its own", async ({ page, request }) => {
  test.setTimeout(120_000);
  const user = await signedInUser(page);
  await page.getByRole("button", { name: "Add a guild" }).click();
  await page.getByLabel("Guild name").fill(`Scroll ${Date.now().toString(36)}`);
  await page.getByRole("button", { name: "Create guild" }).click();
  await expect(page.getByTestId("channel-title")).toHaveText("general");
  const channelId = new URL(page.url()).pathname.split("/").at(-1)!;
  const signedIn = await request.post("/api/v1/auth/authenticate", {
    data: { email: user.email, password: user.password },
  });
  const { accessToken } = (await signedIn.json()) as { accessToken: string };
  const post = poster(request, accessToken, channelId);

  const original = await post("Start here");
  for (let i = 1; i <= 80; i++) await post(`Line ${i}`);
  await post("Reply at the end", original);
  await page.reload();
  await page
    .getByTestId("message")
    .filter({ hasText: "Reply at the end" })
    .getByRole("button", { name: /replying to/ })
    .click();
  await expect.poll(() => inView(page, "Start here")).toBe(true);

  const list = page.getByTestId("message-list");
  const jumpBack = page.getByRole("button", { name: /Jump to present/ });
  for (let i = 0; i < 20 && (await jumpBack.count()) > 0; i++) {
    await list.evaluate((el) => (el.scrollTop = 0));
    await page.waitForTimeout(300);
  }
  await expect(jumpBack).toHaveCount(0);
  await expect(
    page
      .getByTestId("message")
      .filter({ hasText: /^.*Line 40/ })
      .first(),
  ).toBeAttached();

  // at the present again, a new message shows below
  await list.evaluate((el) => (el.scrollTop = 0));
  await post("Live again");
  await expect.poll(() => inView(page, "Live again")).toBe(true);
});
