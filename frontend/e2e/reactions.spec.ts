import { expect, type Page, test } from "@playwright/test";
import { signedInUser } from "./support/auth";

const shot = (name: string) => ({ path: `e2e/screenshots/${name}.png` });

async function createGuild(page: Page, name: string) {
  await page.getByRole("button", { name: "Add a guild" }).click();
  await page.getByLabel("Guild name").fill(`${name} ${Date.now().toString(36)}`);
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

test("two members react live: add, join, leave, who reacted, edit, reload", async ({ browser, page }) => {
  await signedInUser(page);
  await createGuild(page, "React");
  await page.getByRole("button", { name: "Invite people" }).first().click();
  await page.getByRole("button", { name: "Create invite link" }).click();
  const link = (await page.getByTestId("new-invite-link").textContent()) ?? "";
  await page.keyboard.press("Escape");

  const memberContext = await browser.newContext();
  const member = await memberContext.newPage();
  await signedInUser(member);
  await member.goto(new URL(link).pathname);
  await expect(member.getByTestId("connection-status")).toHaveText("Online");

  const mine = await send(page, "Ship it?");
  const theirs = member.getByTestId("message").filter({ hasText: "Ship it?" });

  // the member picks an emoji by name; the owner sees it without reloading
  await theirs.hover();
  await member.getByRole("button", { name: "Add reaction", exact: true }).click();
  await expect(member.getByLabel("Search emoji")).toBeFocused();
  await expect(member.getByRole("button", { name: "Thumbs Up", exact: true }).first()).toBeVisible();
  await member.screenshot(shot("emoji-picker"));
  await member.getByLabel("Search emoji").fill("red heart");
  await member.getByLabel("Search emoji").press("Enter");
  await expect(member.getByLabel("Message #general")).toBeFocused();
  await expect(theirs.getByTestId("reaction")).toHaveText("❤️1");
  await expect(theirs.getByTestId("reaction")).toHaveAttribute("aria-pressed", "true");
  const chip = mine.getByTestId("reaction");
  await expect(chip).toHaveText("❤️1");
  await expect(chip).toHaveAttribute("aria-pressed", "false");

  // the owner joins: both sides count two, and the event of one's own click is not counted again
  await chip.click();
  await expect(theirs.getByTestId("reaction")).toHaveText("❤️2");
  await expect(chip).toHaveText("❤️2");
  await expect(chip).toHaveAttribute("aria-pressed", "true");
  await page.mouse.move(0, 0);
  await chip.hover();
  await expect(page.getByRole("tooltip")).toContainText(/.+ and .+ reacted with ❤️/);
  await page.screenshot(shot("reactions"));

  // an edit keeps the reactions
  await mine.hover();
  await page.getByRole("button", { name: "Edit", exact: true }).click();
  await page.getByLabel("Edit message").fill("Ship it? Edited");
  await page.getByLabel("Edit message").press("Enter");
  await expect(theirs.getByText("(edited)")).toBeVisible();
  await expect(theirs.getByTestId("reaction")).toHaveText("❤️2");
  await expect(chip).toHaveText("❤️2");

  // leaving takes back only one's own, and the server agrees after a reload
  await chip.click();
  await expect(theirs.getByTestId("reaction")).toHaveText("❤️1");
  await page.reload();
  await expect(chip).toHaveText("❤️1");
  await expect(chip).toHaveAttribute("aria-pressed", "false");

  // the last one removes the chip
  await theirs.getByTestId("reaction").click();
  await expect(theirs.getByTestId("reaction")).toHaveCount(0);
  await expect(chip).toHaveCount(0);
  await memberContext.close();
});

test("the picker works by keyboard, and a refused reaction is undone", async ({ page }) => {
  await signedInUser(page);
  await createGuild(page, "Keys");
  const message = await send(page, "Pick one");

  // arrow keys: the first row is "Common", 👍 then ❤️
  await message.hover();
  await page.getByRole("button", { name: "Add reaction", exact: true }).click();
  await expect(page.getByRole("button", { name: "Thumbs Up", exact: true }).first()).toBeVisible();
  await page.keyboard.press("ArrowDown");
  await page.keyboard.press("ArrowRight");
  await page.keyboard.press("Enter");
  await expect(message.getByTestId("reaction")).toHaveText("❤️1");

  // a keycap has "#" in it, which must survive the URL
  await page.getByRole("button", { name: "Add another reaction" }).click();
  await page.getByLabel("Search emoji").fill("hash key");
  const stored = page.waitForResponse((r) => r.request().method() === "PUT" && r.url().includes("/reactions/"));
  await page.getByLabel("Search emoji").press("Enter");
  expect((await stored).status()).toBe(204);
  await expect(message.getByTestId("reaction")).toHaveText(["❤️1", "#️⃣1"]);

  await page.route("**/reactions/**", (route) =>
    route.fulfill({ status: 400, json: { status: 400, code: "validation_failed", message: "no" } }),
  );
  await message.getByTestId("reaction").first().click();
  await expect(message.getByRole("alert")).toContainText("Could not change your reaction");
  await expect(message.getByTestId("reaction").filter({ hasText: "❤️" })).toHaveAttribute("aria-pressed", "true");
});
