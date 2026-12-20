import { expect, type Page, test } from "@playwright/test";
import { signedInUser } from "./support/auth";

const shot = (name: string) => ({ path: `e2e/screenshots/${name}.png` });

async function createGuild(page: Page) {
  await page.getByRole("button", { name: "Add a guild" }).click();
  await page.getByLabel("Guild name").fill(`Who reacted ${Date.now().toString(36)}`);
  await page.getByRole("button", { name: "Create guild" }).click();
  await expect(page.getByTestId("channel-title")).toHaveText("general");
  await expect(page.getByTestId("connection-status")).toHaveText("Online");
}

async function send(page: Page, text: string) {
  await page.getByLabel("Message #general").fill(text);
  await page.getByLabel("Message #general").press("Enter");
  const message = page.getByTestId("message").filter({ hasText: text });
  await expect(message).toBeVisible();
  return message;
}

async function react(page: Page, text: string, emoji: string) {
  const message = page.getByTestId("message").filter({ hasText: text });
  await message.hover();
  await message.getByRole("button", { name: "Add reaction", exact: true }).click();
  await page.getByLabel("Search emoji").fill(emoji);
  await page.getByLabel("Search emoji").press("Enter");
}

test("members see who reacted; the owner removes a reaction and everyone sees it go", async ({ browser, page }) => {
  test.slow();
  await signedInUser(page);
  await createGuild(page);
  await page.getByRole("button", { name: "Invite people" }).first().click();
  await page.getByRole("button", { name: "Create invite link" }).click();
  const link = (await page.getByTestId("new-invite-link").textContent()) ?? "";
  await page.keyboard.press("Escape");
  const memberContext = await browser.newContext();
  const member = await memberContext.newPage();
  await signedInUser(member);
  await member.goto(new URL(link).pathname);
  await expect(member.getByTestId("connection-status")).toHaveText("Online");

  const mine = await send(page, "Who likes it?");
  const theirs = member.getByTestId("message").filter({ hasText: "Who likes it?" });
  await mine.hover();
  await expect(mine.getByRole("button", { name: "View reactions" })).toHaveCount(0); // nothing to view yet
  await react(member, "Who likes it?", "red heart");
  await react(member, "Who likes it?", "hash key"); // "#" must survive the URL
  await expect(mine.getByTestId("reaction")).toHaveText(["❤️1", "#️⃣1"]);
  await mine.getByTestId("reaction").first().click();
  await expect(theirs.getByTestId("reaction")).toHaveText(["❤️2", "#️⃣1"]);

  // a member sees the people, without remove buttons
  await theirs.hover();
  await theirs.getByRole("button", { name: "View reactions" }).hover();
  await member.screenshot(shot("reactions-open"));
  await theirs.getByRole("button", { name: "View reactions" }).click();
  const memberDialog = member.getByRole("dialog", { name: "Reactions" });
  await expect(memberDialog.getByTestId("reaction-user")).toHaveCount(2);
  await expect(memberDialog.getByRole("button", { name: /^Remove/ })).toHaveCount(0);
  await member.screenshot(shot("reactions-member"));

  // the owner: a failure is shown and changes nothing
  await mine.hover();
  await mine.getByRole("button", { name: "View reactions" }).click();
  const dialog = page.getByRole("dialog", { name: "Reactions" });
  await dialog.getByRole("tab", { name: "#️⃣ 1" }).click();
  const row = dialog.getByTestId("reaction-user");
  await expect(row).toHaveCount(1);
  await page.route("**/reactions/**", (route) =>
    route.request().method() === "DELETE" ? route.fulfill({ status: 503, json: { status: 503 } }) : route.continue(),
  );
  await row.hover();
  await row.getByRole("button", { name: /^Remove/ }).click();
  await expect(dialog.getByRole("alert")).toHaveText("Could not remove the reaction. Try again.");
  await expect(row).toHaveCount(1);
  await page.screenshot(shot("reactions-error"));
  await page.unroute("**/reactions/**");

  // then it works: the emoji goes with its last reaction, for everyone, and the first tab takes over
  await row.hover();
  await row.getByRole("button", { name: /^Remove/ }).click();
  await expect(dialog.getByRole("tab")).toHaveCount(1);
  await expect(memberDialog.getByRole("tab")).toHaveCount(1);
  await expect(dialog.getByTestId("reaction-user")).toHaveCount(2);
  await expect(dialog.getByRole("tab", { name: "❤️ 2" })).toHaveAttribute("aria-selected", "true");

  // counts move by one; both people go, one after the other
  await dialog.getByTestId("reaction-user").first().hover();
  await page.screenshot(shot("reactions-owner"));
  await dialog
    .getByRole("button", { name: /^Remove/ })
    .first()
    .click();
  await expect(dialog.getByRole("tab", { name: "❤️ 1" })).toBeVisible();
  await expect(memberDialog.getByRole("tab", { name: "❤️ 1" })).toBeVisible();
  await expect(memberDialog.getByTestId("reaction-user")).toHaveCount(1);
  await dialog.getByTestId("reaction-user").hover();
  await dialog.getByRole("button", { name: /^Remove/ }).click();
  await expect(dialog.getByText("No reactions left on this message.")).toBeVisible();
  await member.keyboard.press("Escape");
  await expect(theirs.getByTestId("reaction")).toHaveCount(0);
  await memberContext.close();
});

test("many emoji scroll, and a long list loads page by page", async ({ page }) => {
  await signedInUser(page);
  await createGuild(page);
  await send(page, "Popular");

  // twenty emoji and sixty people are more than a test can sign up: the answers are made up
  const emojis = [..."👍🎉🦉🔥👀😂😮😢🙏🚀🍕🎸🌈⚡🍀🐈🎲🧠🪴🥁"];
  const people = Array.from({ length: 60 }, (_, i) => String(9_000_000_000 + i));
  await page.route(/\/messages\?/, async (route) => {
    const response = await route.fetch();
    const messages = await response.json();
    for (const m of messages) m.reactions = emojis.map((emoji, i) => ({ emoji, count: 60 - i, me: false }));
    await route.fulfill({ response, json: messages });
  });
  const asked: (string | null)[] = [];
  let failing = true;
  await page.route(/\/reactions\//, async (route) => {
    const url = new URL(route.request().url());
    const after = url.searchParams.get("after");
    asked.push(after);
    if (after && failing) return route.fulfill({ status: 503, json: { status: 503 } });
    const start = after ? people.indexOf(after) + 1 : 0;
    const page25 = people.slice(start, start + Number(url.searchParams.get("limit")));
    return route.fulfill({ json: page25.map((userId) => ({ userId })) });
  });
  await page.reload();
  const message = page.getByTestId("message").filter({ hasText: "Popular" });
  await message.hover();
  await message.getByRole("button", { name: "View reactions" }).click();
  const dialog = page.getByRole("dialog", { name: "Reactions" });
  const rows = dialog.getByTestId("reaction-user");
  await expect(rows).toHaveCount(25);
  expect(asked).toEqual([null]); // the next page waits for the scroll

  // a failed page asks before it tries again
  await rows.last().scrollIntoViewIfNeeded();
  await dialog.getByText("Loading more…").scrollIntoViewIfNeeded();
  await expect(dialog.getByText("Could not load more.")).toBeVisible({ timeout: 10_000 });
  failing = false;
  await dialog.getByRole("button", { name: "Try again" }).click();
  await expect(rows).toHaveCount(50);
  await dialog.getByText("Loading more…").scrollIntoViewIfNeeded();
  await expect(rows).toHaveCount(60);
  await expect(dialog.getByText("Loading more…")).toHaveCount(0);

  await expect(dialog.getByRole("button", { name: "Previous emoji" })).toHaveCount(0);
  await page.screenshot(shot("reactions-many"));
  await dialog.getByRole("button", { name: "More emoji" }).click();
  await expect(dialog.getByRole("button", { name: "Previous emoji" })).toBeVisible();
  await page.screenshot(shot("reactions-many-scrolled"));
  await dialog.getByRole("tab", { name: "🥁 41" }).click();
  await expect(dialog.getByRole("tab", { name: "🥁 41" })).toHaveAttribute("aria-selected", "true");
  await expect(dialog.getByRole("button", { name: "More emoji" })).toHaveCount(0);
});
