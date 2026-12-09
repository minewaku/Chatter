import { expect, test, type Page } from "@playwright/test";
import { signedInUser } from "./support/auth";

const shot = (name: string) => ({ path: `e2e/screenshots/${name}.png` });

async function createGuild(page: Page, name: string) {
  await page.getByRole("button", { name: "Add a guild" }).click();
  await page.getByLabel("Guild name").fill(name);
  await page.getByRole("button", { name: "Create guild" }).click();
  // A new guild starts with #general and opens it.
  await expect(page.getByTestId("channel-title")).toHaveText("general");
}

async function openGuildMenu(page: Page, name: string) {
  await page.getByRole("complementary").getByRole("button", { name }).click();
}

test("owner creates a guild, manages channels, renames and deletes it", async ({ page }) => {
  await signedInUser(page);
  const name = `Guild ${Date.now().toString(36)}`;
  await createGuild(page, name);
  await expect(page.getByRole("link", { name })).toBeVisible(); // in the rail

  await page.getByRole("button", { name: "Create channel" }).click();
  await page.getByLabel("Channel name").fill("random");
  await page.getByLabel("Topic").fill("Anything goes");
  await page.getByRole("button", { name: "Create channel" }).last().click();
  await expect(page.getByTestId("channel-title")).toHaveText("random");
  await expect(page.getByText("Anything goes")).toBeVisible();
  await expect(page.getByRole("dialog")).toHaveCount(0);
  await page.screenshot(shot("guild"));

  await page.getByRole("list", { name: "Channels" }).getByRole("link", { name: "random" }).hover();
  await page.getByRole("button", { name: "Edit channel random" }).click();
  await page.getByLabel("Channel name").fill("off-topic");
  await page.getByRole("button", { name: "Save changes" }).click();
  await expect(page.getByTestId("channel-title")).toHaveText("off-topic");

  await page.getByRole("list", { name: "Channels" }).getByRole("link", { name: "off-topic" }).hover();
  await page.getByRole("button", { name: "Edit channel off-topic" }).click();
  await page.getByRole("button", { name: "Delete channel" }).click();
  await page.getByRole("alertdialog").getByRole("button", { name: "Delete channel" }).click();
  await expect(page.getByTestId("channel-title")).toHaveText("general");
  await expect(page.getByRole("list", { name: "Channels" }).getByRole("link")).toHaveCount(1);

  const renamed = `${name} renamed`;
  await openGuildMenu(page, name);
  await page.getByRole("menuitem", { name: "Guild settings" }).click();
  await page.getByLabel("Guild name").fill(renamed);
  await page.getByRole("button", { name: "Save changes" }).click();
  await expect(page.getByRole("dialog").getByText(renamed, { exact: true })).toBeVisible();
  await page.screenshot(shot("guild-settings"));
  // The open dialog hides the rest of the page from the accessibility tree; close it to check the rail.
  await page.keyboard.press("Escape");
  await expect(page.getByRole("link", { name: renamed })).toBeVisible();

  await openGuildMenu(page, renamed);
  await page.getByRole("menuitem", { name: "Guild settings" }).click();
  await page.getByRole("tab", { name: "Ownership" }).click();
  await page.getByRole("button", { name: "Delete guild" }).click();
  await page.getByRole("alertdialog").getByRole("button", { name: "Delete guild" }).click();
  await expect(page).toHaveURL(/\/channels\/@me$/);
  await expect(page.getByRole("link", { name: renamed })).toHaveCount(0);
});

test("a member joins with an invite link, then the owner bans them", async ({ browser, page }) => {
  await signedInUser(page);
  const name = `Invite ${Date.now().toString(36)}`;
  await createGuild(page, name);

  await openGuildMenu(page, name);
  await page.getByRole("menuitem", { name: "Invite people" }).click();
  await page.getByRole("button", { name: "Create invite link" }).click();
  const link = (await page.getByTestId("new-invite-link").textContent()) ?? "";
  expect(link).toMatch(/\/invite\/\S+$/);
  await expect(page.getByTestId("invite-row")).toHaveCount(1);
  await page.screenshot(shot("guild-invite"));
  await page.keyboard.press("Escape");

  const memberContext = await browser.newContext();
  const member = await memberContext.newPage();
  await signedInUser(member);
  await member.goto(new URL(link).pathname);
  await expect(member.getByTestId("channel-title")).toHaveText("general");
  await expect(member.getByTestId("member-row")).toHaveCount(2);
  // Members get no owner tools.
  await expect(member.getByRole("button", { name: "Create channel" })).toHaveCount(0);

  await page.reload();
  await expect(page.getByTestId("member-row")).toHaveCount(2);
  await page.screenshot(shot("guild-members"));
  const row = page.getByTestId("member-row").filter({ hasNot: page.getByLabel("Owner") });
  await row.hover();
  await row.getByRole("button", { name: /^Manage / }).click();
  await page.getByRole("menuitem", { name: "Ban" }).click();
  await page.getByLabel("Reason (optional)").fill("e2e");
  await page.getByRole("alertdialog").getByRole("button", { name: "Ban" }).click();
  await expect(page.getByTestId("member-row")).toHaveCount(1);

  // The banned user cannot come back through the same invite.
  await member.goto(new URL(link).pathname);
  await expect(member.getByRole("alert")).toHaveText("You cannot join this guild.");

  await openGuildMenu(page, name);
  await page.getByRole("menuitem", { name: "Guild settings" }).click();
  await page.getByRole("tab", { name: "Bans" }).click();
  await expect(page.getByText("e2e", { exact: true })).toBeVisible();
  await memberContext.close();
});
