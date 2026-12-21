/// <reference lib="dom" />
// page.evaluate callbacks run in the browser
import { expect, type Page, test } from "@playwright/test";
import { signedInUser } from "./support/auth";

const shot = (name: string) => ({ path: `e2e/screenshots/${name}.png` });

// the longest the service takes: 32 and 190 characters
const LONG_NAME = "Maximilianna Featherstone-Okafor";
const LONG_BIO =
  "Sound designer by day, night-shift gardener by choice. I record rain on tin roofs, tram bells and old fridges, then turn them into interface sounds. Ask me about the owl. Replies after 8 PM.";

async function banner(page: Page): Promise<Buffer> {
  const base64 = await page.evaluate(() => {
    const canvas = document.createElement("canvas");
    [canvas.width, canvas.height] = [1000, 400];
    const context = canvas.getContext("2d")!;
    context.fillStyle = "#2ee6ff";
    context.fillRect(0, 0, 1000, 400);
    context.fillStyle = "#7c4dff";
    context.fillRect(600, 0, 400, 400);
    return canvas.toDataURL("image/png").split(",")[1]!;
  });
  return Buffer.from(base64, "base64");
}

async function say(page: Page, text: string) {
  await page.getByLabel("Message #general").fill(text);
  await page.getByLabel("Message #general").press("Enter");
}

test("a profile opens from a message and the member list, with the actions each viewer has", async ({
  browser,
  page,
}) => {
  test.slow();
  await signedInUser(page);
  await page.getByRole("button", { name: "Add a guild" }).click();
  await page.getByLabel("Guild name").fill(`Profiles ${Date.now().toString(36)}`);
  await page.getByRole("button", { name: "Create guild" }).click();
  await expect(page.getByTestId("channel-title")).toHaveText("general");
  await page.getByRole("button", { name: "Invite people" }).first().click();
  await page.getByRole("button", { name: "Create invite link" }).click();
  const link = (await page.getByTestId("new-invite-link").textContent()) ?? "";
  await page.keyboard.press("Escape");

  const memberContext = await browser.newContext();
  const member = await memberContext.newPage();
  await signedInUser(member);
  await member.goto(new URL(link).pathname);
  await expect(member.getByTestId("channel-title")).toHaveText("general");
  await say(member, "Hello from the member");
  await say(page, "Hello from the owner");
  const memberMessage = page.getByRole("article", { name: /: Hello from the member$/ });
  await expect(memberMessage).toBeVisible();

  // the owner has the member's empty profile in the cache before it changes
  const card = page.getByTestId("profile-popover");
  await memberMessage.getByRole("button", { name: /^Profile of/ }).click();
  await expect(card.getByText("Member since")).toBeVisible();
  await page.screenshot(shot("profile-bare"));
  await page.keyboard.press("Escape");
  await expect(card).toHaveCount(0);

  // own profile: only "Edit profile", which opens the settings
  const ownCard = member.getByTestId("profile-popover");
  await member
    .getByRole("article", { name: /: Hello from the member$/ })
    .getByRole("button", { name: /^Profile of/ })
    .click();
  await expect(ownCard.getByText("Member since")).toBeVisible();
  await expect(ownCard.getByRole("button")).toHaveCount(1);
  await member.screenshot(shot("profile-own"));
  await ownCard.getByRole("button", { name: "Edit profile" }).click();
  const settings = member.getByRole("dialog", { name: "Settings" });
  await settings.getByLabel("Display name").fill(LONG_NAME);
  await settings.getByLabel("Bio").fill(LONG_BIO);
  await settings.getByRole("button", { name: "Save changes" }).click();
  await expect(settings.getByRole("button", { name: "Save changes" })).toBeDisabled();
  // the toast answers the save; closing it leaves the settings open
  const toasts = member.getByTestId("toaster");
  await expect(toasts).toContainText("Profile saved");
  await member.screenshot(shot("toast-profile-saved"));
  await toasts.getByRole("button", { name: "Dismiss" }).click();
  await expect(toasts.getByRole("listitem")).toHaveCount(0);
  await expect(settings).toBeVisible();
  await member
    .getByTestId("profile-banner-input")
    .setInputFiles({ name: "banner.png", mimeType: "image/png", buffer: await banner(member) });
  await member.getByRole("dialog", { name: "Crop your banner" }).getByRole("button", { name: "Apply" }).click();
  await expect(settings.getByTestId("profile-banner")).toHaveAttribute("style", /url/, { timeout: 20_000 });
  await member.screenshot(shot("profile-settings"));
  await member.keyboard.press("Escape");

  // a member sees the owner's badge and no actions
  await member
    .getByTestId("member-row")
    .filter({ has: member.getByLabel("Owner") })
    .getByRole("button")
    .click();
  await expect(ownCard.getByText("OWNER", { exact: true })).toBeVisible();
  await expect(ownCard.getByText("Member since")).toBeVisible();
  await expect(ownCard.getByRole("button")).toHaveCount(0);
  await member.keyboard.press("Escape");

  // the owner sees the new bio and banner, from the member list and from the message
  const row = page.getByTestId("member-row").filter({ hasNot: page.getByLabel("Owner") });
  await row.getByRole("button").first().click();
  await expect(card.getByText(LONG_BIO)).toBeVisible();
  await expect(card.getByTestId("profile-banner")).toHaveAttribute("style", /url/);
  await expect(card.getByLabel("Online")).toBeVisible();
  const [cardBox, rowBox] = [await card.boundingBox(), await row.boundingBox()];
  expect(cardBox!.x + cardBox!.width).toBeLessThan(rowBox!.x);
  expect(rowBox!.x + rowBox!.width).toBeLessThan(1440); // the long name truncates inside the column
  await page.screenshot(shot("profile-members"));
  await page.keyboard.press("Escape");
  await expect(card).toHaveCount(0);

  const author = memberMessage.getByRole("button", { name: LONG_NAME, exact: true });
  await author.click();
  await expect(card.getByText(LONG_BIO)).toBeVisible();
  await expect(card.getByRole("button", { name: "Transfer ownership" })).toBeVisible();
  await expect(card.getByRole("button", { name: "Ban" })).toBeVisible();
  await page.screenshot(shot("profile-owner-view"));

  // the confirm dialog outlives the popover; afterwards the author has left: no date, no actions
  await card.getByRole("button", { name: "Kick" }).click();
  await expect(card).toHaveCount(0);
  await page.getByRole("alertdialog").getByRole("button", { name: "Kick" }).click();
  await expect(page.getByRole("alertdialog")).toHaveCount(0);
  await expect(page.getByTestId("member-row")).toHaveCount(1);
  await author.click();
  await expect(card.getByText(LONG_BIO)).toBeVisible();
  await expect(card.getByText("Member since")).toHaveCount(0);
  await expect(card.getByRole("button")).toHaveCount(0);
  await expect(card.getByLabel("Online")).toHaveCount(0);
  await page.screenshot(shot("profile-left"));
  await memberContext.close();
});

test("a profile that does not load offers another try", async ({ page }) => {
  await signedInUser(page);
  await page.getByRole("button", { name: "Add a guild" }).click();
  await page.getByLabel("Guild name").fill(`Profiles ${Date.now().toString(36)}`);
  let answer: "fail" | "hang" | "pass" = "fail";
  let release = () => {};
  await page.route(/\/api\/v1\/profiles\?/, async (route) => {
    if (answer === "fail") return route.fulfill({ status: 404, json: { code: "not_found" } });
    if (answer === "hang") await new Promise<void>((resolve) => (release = resolve));
    return route.continue();
  });
  await page.getByRole("button", { name: "Create guild" }).click();
  await page.getByTestId("member-row").getByRole("button").click();
  const card = page.getByTestId("profile-popover");
  await expect(card.getByRole("alert")).toHaveText("Could not load this profile.", { timeout: 20_000 });
  await page.screenshot(shot("profile-error"));
  answer = "hang";
  await card.getByRole("button", { name: "Try again" }).click();
  await expect(card.locator("[aria-busy=true]")).toBeVisible();
  await page.screenshot(shot("profile-loading"));
  answer = "pass";
  release();
  await expect(card.getByRole("button", { name: "Edit profile" })).toBeVisible();
});
