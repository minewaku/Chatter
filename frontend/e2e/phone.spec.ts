import { expect, type Page, test } from "@playwright/test";
import { channelUrl, mockApi } from "./support/mock-api";

// The phone layout (below 768 px), against a mocked API: specs/021-phone-layout has the design boards.
test.use({ viewport: { width: 390, height: 844 }, hasTouch: true, isMobile: true });

async function shot(page: Page, name: string) {
  await page.evaluate(() => document.fonts.ready);
  await page.waitForTimeout(350); // sheets and drawers slide in
  // nothing may be wider than the screen
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390);
  await page.screenshot({ path: `e2e/screenshots/phone/${name}.png` });
}

/** A quick horizontal swipe; Playwright itself only taps. */
async function swipe(page: Page, from: number, to: number) {
  const touch = await page.context().newCDPSession(page);
  const y = 500;
  await touch.send("Input.dispatchTouchEvent", { type: "touchStart", touchPoints: [{ x: from, y }] });
  for (const part of [0.3, 0.6, 1])
    await touch.send("Input.dispatchTouchEvent", {
      type: "touchMove",
      touchPoints: [{ x: from + (to - from) * part, y }],
    });
  await touch.send("Input.dispatchTouchEvent", { type: "touchEnd", touchPoints: [] });
}

test.describe("signed out", () => {
  test("auth pages", async ({ page }) => {
    await mockApi(page, { as: null });
    await page.goto("/login");
    await expect(page.getByRole("heading", { name: "Welcome back" })).toBeVisible();
    await shot(page, "Login");
    await page.getByRole("link", { name: "Register" }).click();
    await page.getByRole("button", { name: "Register" }).click();
    await shot(page, "Register");
    await page.goto("/verify-email");
    await shot(page, "VerifyEmail");
    await page.goto("/forgot-password");
    await page.getByLabel("Email").fill("rhea@example.com");
    await page.getByRole("button", { name: "Send reset link" }).click();
    await expect(page.getByRole("status")).toBeVisible();
    await shot(page, "Forgot");
    await page.goto("/reset-password?token=t");
    await shot(page, "Reset");
  });

  test("link results", async ({ page }) => {
    await mockApi(page, {
      as: null,
      answers: {
        "GET /auth/verification/confirm": { status: "verified" },
        "GET /users/email-change/confirm": { status: "already_confirmed" },
      },
    });
    await page.goto("/verify-email/confirm?token=t");
    await expect(page.getByRole("heading", { name: "Email verified" })).toBeVisible();
    await shot(page, "VerifyOk");
    await page.goto("/verify-email/confirm");
    await shot(page, "VerifyInvalid");
    await page.goto("/email-change/confirm?token=t");
    await expect(page.getByRole("heading", { name: "Already confirmed" })).toBeVisible();
    await shot(page, "ChangeAlready");
  });
});

test("home", async ({ page }) => {
  await mockApi(page);
  await page.goto("/channels/@me");
  await expect(page.getByText("Owner · 8 members")).toBeVisible();
  await expect(page.getByText("6 online").first()).toBeVisible();
  await shot(page, "Home");
  await page.getByRole("link", { name: "Night Owls Studio" }).tap();
  await expect(page.getByTestId("channel-title")).toHaveText("general");
});

test("home without a guild", async ({ page }) => {
  await mockApi(page, { guilds: false });
  await page.goto("/channels/@me");
  await expect(page.getByText("Create a guild or join")).toBeVisible();
  await shot(page, "HomeEmpty");
});

test("guild and its drawers", async ({ page }) => {
  const api = await mockApi(page);
  await page.goto(channelUrl);
  await expect(page.getByText("pushing in a minute")).toBeVisible();
  for (const userId of ["104", "105", "106"])
    api.dispatch("TYPING_START", { guildId: "9001", channelId: "7001", userId });
  await expect(page.getByText("and 2 more are typing")).toBeVisible();
  await shot(page, "Guild");

  // choosing a channel closes the drawer; another guild keeps it open to choose one there
  await page.getByRole("button", { name: "Open guilds and channels" }).tap();
  const drawer = page.getByRole("dialog", { name: "Guilds and channels" });
  await shot(page, "NavOwner");
  await drawer.getByRole("link", { name: "design-crit" }).tap();
  await expect(drawer).toBeHidden();
  await expect(page.getByTestId("channel-title")).toHaveText("design-crit");
  await swipe(page, 80, 320);
  await drawer.getByRole("link", { name: "Pixel Kitchen" }).tap();
  await expect(page).toHaveURL(/90020$/);
  await expect(drawer).toBeVisible();
  await swipe(page, 300, 60);
  await expect(drawer).toBeHidden();

  await swipe(page, 320, 80);
  const members = page.getByRole("dialog", { name: "Members" });
  await expect(members.getByText("Offline — 2")).toBeVisible();
  await shot(page, "Members");
  await page.touchscreen.tap(30, 500); // the dimmed part
  await expect(members).toBeHidden();
});

test("a member's drawer", async ({ page }) => {
  await mockApi(page, { as: "mira" });
  await page.goto(channelUrl);
  await page.getByRole("button", { name: "Open guilds and channels" }).tap();
  await expect(page.getByRole("button", { name: "Create channel" })).toBeHidden();
  await shot(page, "Nav");
});

test("invite and not found", async ({ page }) => {
  await mockApi(page, { answers: { "POST /invites/owls-7Qx2/join": 404 } });
  await page.goto("/invite/owls-7Qx2");
  await expect(page.getByRole("heading", { name: "Could not join" })).toBeVisible();
  await shot(page, "JoinFailed");
  await page.goto("/nowhere");
  await shot(page, "NotFound");
});

/** Holds a finger on the message, as the hover toolbar has no place on a touch screen. */
async function hold(page: Page, author: string) {
  const box = (await page.getByRole("article", { name: new RegExp(`^${author}:`) }).boundingBox())!;
  const touch = await page.context().newCDPSession(page);
  const at = { x: box.x + 200, y: box.y + box.height - 12 };
  await touch.send("Input.dispatchTouchEvent", { type: "touchStart", touchPoints: [at] });
  const sheet = page.getByRole("dialog", { name: "Message actions" });
  await expect(sheet).toBeVisible();
  await touch.send("Input.dispatchTouchEvent", { type: "touchEnd", touchPoints: [] });
  return sheet;
}

test("message actions", async ({ page }) => {
  const api = await mockApi(page, { as: "mira" });
  await page.goto(channelUrl);
  let sheet = await hold(page, "Rhea");
  await expect(sheet.getByRole("button", { name: "Edit" })).toBeHidden();
  await expect(sheet.getByRole("button", { name: "Delete" })).toBeHidden();
  await shot(page, "MessageActions");
  await sheet.getByRole("button", { name: "React with 👍" }).tap();
  await expect(sheet).toBeHidden();
  await expect.poll(() => api.writes).toContain("PUT /channels/7001/messages/5004/reactions/👍/@me");

  sheet = await hold(page, "Tobi Rhodes");
  await expect(sheet.getByRole("button", { name: "View reactions" })).toBeHidden();
  await sheet.getByRole("button", { name: "More emoji" }).tap();
  const picker = page.getByRole("dialog", { name: "Emoji picker" });
  await expect(picker.getByRole("button").first()).toBeVisible();
  await shot(page, "Emoji");
  await picker.getByRole("button").nth(3).tap();
  await expect(picker).toBeHidden();
  await expect.poll(() => api.writes.filter((w) => w.includes("/5005/reactions/")).length).toBe(1);

  // dragging a sheet down closes it
  sheet = await hold(page, "Tobi Rhodes");
  await page.waitForTimeout(300);
  const top = (await sheet.boundingBox())!.y;
  const touch = await page.context().newCDPSession(page);
  await touch.send("Input.dispatchTouchEvent", { type: "touchStart", touchPoints: [{ x: 195, y: top + 12 }] });
  for (const y of [top + 60, top + 130])
    await touch.send("Input.dispatchTouchEvent", { type: "touchMove", touchPoints: [{ x: 195, y }] });
  await touch.send("Input.dispatchTouchEvent", { type: "touchEnd", touchPoints: [] });
  await expect(sheet).toBeHidden();
});

test("the owner's own message", async ({ page }) => {
  const api = await mockApi(page);
  await page.goto(channelUrl);
  let sheet = await hold(page, "Rhea");
  await shot(page, "MessageOwn");
  await sheet.getByRole("button", { name: "Edit" }).tap();
  const box = page.getByLabel("Edit message");
  await expect(box).toBeFocused();
  await shot(page, "Edit");
  await box.press("Enter"); // a new line, not a save
  await box.pressSequentially("Thanks!");
  await page.getByRole("button", { name: "Save" }).tap();
  await expect(box).toBeHidden();
  expect(api.writes.filter((w) => w.startsWith("PATCH"))).toHaveLength(1);
  expect(api.writes.at(-1)).toContain("\\nThanks!");

  sheet = await hold(page, "Rhea");
  await sheet.getByRole("button", { name: "View reactions" }).tap();
  const reactions = page.getByRole("dialog", { name: "Reactions" });
  await expect(reactions.getByTestId("reaction-user")).toHaveCount(4);
  await shot(page, "Reactions");
  await reactions.getByRole("button", { name: "Close" }).tap();
  sheet = await hold(page, "Rhea");
  await sheet.getByRole("button", { name: "Delete" }).tap();
  const confirm = page.getByRole("alertdialog");
  await expect(confirm).toBeVisible();
  await shot(page, "Delete");
  await page.touchscreen.tap(195, 100); // beside the sheet
  await expect(confirm).toBeHidden();
});

test("replying", async ({ page }) => {
  const api = await mockApi(page);
  await page.goto(channelUrl);
  const sheet = await hold(page, "Tobi Rhodes");
  await sheet.getByRole("button", { name: "Reply" }).tap();
  const field = page.getByLabel("Message #general");
  await expect(field).toBeFocused();
  await field.pressSequentially("One");
  await field.press("Enter");
  await field.pressSequentially("Two");
  await page.route("**/attachments", () => undefined); // keeps uploading
  await page.setInputFiles("input[type=file]", {
    name: "plan-cards-spacing.png",
    mimeType: "image/png",
    buffer: Buffer.from("x"),
  });
  await shot(page, "Reply");
  expect(api.writes.filter((w) => w.endsWith("}") && w.includes("/messages"))).toHaveLength(0);
});

test("sending keeps the field focused", async ({ page }) => {
  const api = await mockApi(page);
  await page.goto(channelUrl);
  const field = page.getByLabel("Message #general");
  await field.tap();
  await field.pressSequentially("Hello");
  await page.getByRole("button", { name: "Send" }).tap();
  await expect.poll(() => api.writes.some((w) => w.includes('"content":"Hello"'))).toBe(true);
  await expect(field).toBeFocused();
});

test("older history", async ({ page }) => {
  const api = await mockApi(page, { longHistory: true });
  await page.goto(channelUrl);
  await page.getByRole("button", { name: /@/ }).last().tap();
  const present = page.getByRole("button", { name: /Jump to present/ });
  await expect(present).toBeVisible();
  api.dispatch("MESSAGE_CREATE", {
    id: "6000",
    guildId: "9001",
    channelId: "7001",
    authorId: "104",
    content: "New here",
    attachments: [],
    createdAt: new Date().toISOString(),
  });
  await expect(present).toContainText("New messages");
  await shot(page, "Jump");
  await present.tap();
  await expect(present).toBeHidden();
});

test("profiles", async ({ page }) => {
  await mockApi(page);
  await page.goto(channelUrl);
  const sheet = page.getByTestId("profile-popover");
  await page.getByRole("button", { name: "Tobi Rhodes" }).last().tap();
  await expect(sheet.getByText("Mar 12, 2026")).toBeVisible();
  await expect(sheet.getByRole("button", { name: "Kick" })).toBeVisible();
  await shot(page, "ProfileOwnerView");
  await sheet.getByRole("button", { name: "Ban" }).tap();
  await expect(page.getByRole("alertdialog")).toBeVisible();
  await expect(sheet).toBeHidden();
  await shot(page, "Ban");
  await page.getByRole("button", { name: "Cancel" }).tap();
  await expect(page.getByRole("alertdialog")).toBeHidden();
  await page.getByRole("button", { name: "Show member list" }).tap();
  await page.getByRole("dialog", { name: "Members" }).getByRole("button", { name: "Rhea" }).tap();
  await sheet.getByRole("button", { name: "Edit profile" }).tap();
  await expect(page.getByRole("dialog", { name: "Settings" })).toBeVisible();
});

test("a member's view of profiles", async ({ page }) => {
  await mockApi(page, { as: "mira" });
  await page.goto(channelUrl);
  const sheet = page.getByTestId("profile-popover");
  await page.getByRole("button", { name: "Tobi Rhodes" }).last().tap();
  await expect(sheet.getByText("Mar 12, 2026")).toBeVisible();
  await expect(sheet.getByRole("button", { name: "Kick" })).toBeHidden();
  await shot(page, "Profile");
  await page.touchscreen.tap(195, 60);
  await expect(sheet).toBeHidden();
  await page.getByRole("button", { name: "Show member list" }).tap();
  await page.getByRole("dialog", { name: "Members" }).getByRole("button", { name: "Mira Kové" }).tap();
  await expect(sheet.getByRole("button", { name: "Edit profile" })).toBeVisible();
  await shot(page, "ProfileOwn");
});

async function openGuildMenu(page: Page) {
  await page.goto(channelUrl);
  await page.getByRole("button", { name: "Open guilds and channels" }).tap();
  await page.getByRole("button", { name: "Night Owls Studio" }).tap();
}

test("the owner's guild menu and invites", async ({ page }) => {
  await mockApi(page, { answers: { "DELETE /invites/hTKzmak": 500 } });
  await openGuildMenu(page);
  await expect(page.getByRole("button", { name: "Guild settings" })).toBeVisible();
  await shot(page, "GuildMenuOwner");
  await page.getByRole("dialog", { name: "Night Owls Studio" }).getByRole("button", { name: "Invite people" }).tap();
  await expect(page.getByTestId("invite-row")).toHaveCount(3);
  await shot(page, "Invite");
  await page.getByRole("button", { name: "Revoke invite hTKzmak" }).tap();
  await expect(page.getByText("Couldn't revoke the invite")).toBeVisible();
  await shot(page, "ToastFailed");
  await page.getByRole("button", { name: "Dismiss" }).tap();
  await page.getByRole("button", { name: "Close" }).tap();
  // the drawer is still there, and its "+" adds a guild
  await page.getByRole("button", { name: "Add a guild" }).tap();
  await expect(page.getByLabel("Guild name")).toBeVisible();
  await shot(page, "AddGuild");
});

test("a member leaves", async ({ page }) => {
  await mockApi(page, { as: "mira" });
  await openGuildMenu(page);
  await expect(page.getByRole("button", { name: "Leave guild" })).toBeVisible();
  await shot(page, "GuildMenuMember");
  await page.getByRole("button", { name: "Leave guild" }).tap();
  await expect(page.getByRole("alertdialog")).toBeVisible();
  await shot(page, "Leave");
});

test("channel dialogs and toasts", async ({ page }) => {
  await mockApi(page);
  await page.goto(channelUrl);
  await page.getByRole("button", { name: "Open guilds and channels" }).tap();
  await page.getByRole("button", { name: "Edit channel general" }).tap();
  await expect(page.getByRole("button", { name: "Delete channel" })).toBeVisible();
  await shot(page, "ChannelEdit");
  await page.getByRole("button", { name: "Save changes" }).tap();
  await expect(page.getByText("Channel saved")).toBeVisible();
  await page.getByRole("button", { name: "Create channel" }).tap();
  await page.getByLabel("Channel name").fill("late-night-builds");
  await shot(page, "ChannelCreate");
  await page.getByRole("dialog", { name: "Create a channel" }).getByRole("button", { name: "Create channel" }).tap();
  await expect(page.getByText("Channel created")).toBeVisible();
  await expect(page.getByRole("dialog", { name: "Guilds and channels" })).toBeHidden();
  await shot(page, "Toasts");
});

test("guild settings", async ({ page }) => {
  await mockApi(page);
  await openGuildMenu(page);
  await page.getByRole("button", { name: "Guild settings" }).tap();
  await expect(page.getByLabel("Description")).toBeVisible();
  await shot(page, "GuildOverview");
  await page.getByRole("tab", { name: "Bans" }).tap();
  await expect(page.getByRole("button", { name: "Lift ban" })).toHaveCount(2);
  await shot(page, "GuildBans");
  await page.getByRole("tab", { name: "Ownership" }).tap();
  await page.getByLabel("New owner").selectOption({ label: "Tobi Rhodes" });
  await shot(page, "GuildOwnership");
  await page.getByRole("button", { name: "Close" }).tap(); // the back button
  await expect(page.getByRole("dialog", { name: "Guild settings" })).toBeHidden();
});

test("settings", async ({ page }) => {
  await mockApi(page, { as: "mira" });
  await page.goto("/channels/@me");
  await page.getByRole("button", { name: "Settings" }).tap();
  const save = page.getByRole("button", { name: "Save changes" });
  await page.getByLabel("Display name").fill("Mira K");
  await expect(save).toBeInViewport({ ratio: 1 });
  await shot(page, "SettingsProfile");
  await page.setViewportSize({ width: 390, height: 460 }); // as with the keyboard open
  await page.getByLabel("Bio").focus();
  await expect(save).toBeInViewport({ ratio: 1 });
  await page.setViewportSize({ width: 390, height: 844 });
  await page.getByRole("tab", { name: "Account" }).tap();
  await expect(page.getByTestId("account-session")).toHaveCount(2);
  await shot(page, "SettingsAccount");
  await page.getByRole("button", { name: "Close account" }).scrollIntoViewIfNeeded();
  await shot(page, "SettingsAccountEnd");
});
