import { expect, test } from "@playwright/test";
import { signedInUser } from "./support/auth";

const shot = (name: string) => ({ path: `e2e/screenshots/${name}.png` });

test("two members chat live: send, typing, reply, edit, delete", async ({ browser, page }) => {
  await signedInUser(page);
  const name = `Chat ${Date.now().toString(36)}`;
  await page.getByRole("button", { name: "Add a guild" }).click();
  await page.getByLabel("Guild name").fill(name);
  await page.getByRole("button", { name: "Create guild" }).click();
  await expect(page.getByTestId("channel-title")).toHaveText("general");
  await expect(page.getByTestId("connection-status")).toHaveText("Online");

  await page.getByRole("button", { name: "Invite people" }).first().click();
  await page.getByRole("button", { name: "Create invite link" }).click();
  const link = (await page.getByTestId("new-invite-link").textContent()) ?? "";
  await page.keyboard.press("Escape");

  const memberContext = await browser.newContext();
  const member = await memberContext.newPage();
  await signedInUser(member);
  await member.goto(new URL(link).pathname);
  await expect(member.getByTestId("channel-title")).toHaveText("general");
  await expect(member.getByTestId("connection-status")).toHaveText("Online");

  // the owner sees the new member arrive without reloading
  await expect(page.getByTestId("member-row")).toHaveCount(2);

  // typing shows on the other side, then the message arrives live
  const composer = page.getByLabel("Message #general");
  await composer.fill("Hello from the owner");
  await expect(member.getByText("is typing…")).toBeVisible();
  await composer.press("Enter");
  await expect(member.getByTestId("message").filter({ hasText: "Hello from the owner" })).toBeVisible();

  // reply from the member
  await member.getByTestId("message").filter({ hasText: "Hello from the owner" }).hover();
  await member.getByRole("button", { name: "Reply", exact: true }).click();
  await member.getByLabel("Message #general").fill("Hi back");
  await member.getByLabel("Message #general").press("Enter");
  const reply = page.getByTestId("message").filter({ hasText: "Hi back" });
  await expect(reply).toBeVisible();
  await expect(reply.getByText("replying to")).toBeVisible();

  // the owner edits their message; the member sees the change (the reply quotes it too, hence the label)
  await page.getByRole("article", { name: /: Hello from the owner$/ }).hover();
  await page.getByRole("button", { name: "Edit", exact: true }).click();
  await page.getByLabel("Edit message").fill("Hello, edited");
  await page.getByLabel("Edit message").press("Enter");
  const edited = member.getByRole("article", { name: /: Hello, edited$/ });
  await expect(edited).toBeVisible();
  await expect(edited.getByText("(edited)")).toBeVisible();
  await page.screenshot(shot("messages"));

  // the owner may delete the member's message
  await reply.hover();
  await reply.getByRole("button", { name: "Delete", exact: true }).click();
  await page.getByRole("alertdialog").getByRole("button", { name: "Delete" }).click();
  await expect(member.getByTestId("message").filter({ hasText: "Hi back" })).toHaveCount(0);
  await memberContext.close();
});

test("editing a message can remove its attachments", async ({ page }) => {
  await signedInUser(page);
  await page.getByRole("button", { name: "Add a guild" }).click();
  await page.getByLabel("Guild name").fill(`Files ${Date.now().toString(36)}`);
  await page.getByRole("button", { name: "Create guild" }).click();
  await expect(page.getByTestId("connection-status")).toHaveText("Online");

  const composer = page.getByLabel("Message #general");
  await page.locator('input[type="file"]').setInputFiles([
    { name: "keep.txt", mimeType: "text/plain", buffer: Buffer.from("kept") },
    { name: "drop.txt", mimeType: "text/plain", buffer: Buffer.from("dropped") },
  ]);
  // sending waits for every upload to finish
  await expect(page.getByRole("button", { name: "Remove keep.txt" })).toBeVisible();
  await expect(page.getByRole("button", { name: "Remove drop.txt" })).toBeVisible();
  await composer.fill("Two files");
  await composer.press("Enter");
  const message = page.getByTestId("message").filter({ hasText: "Two files" });
  await expect(message.getByText("drop.txt")).toBeVisible();

  await message.hover();
  await page.getByRole("button", { name: "Edit", exact: true }).click();
  await message.getByRole("button", { name: "Remove drop.txt" }).click();
  // the keyboard still reaches the edit box after the button is gone
  await expect(page.getByLabel("Edit message")).toBeFocused();
  await page.keyboard.press("Enter");
  await expect(message.getByText("(edited)")).toBeVisible();
  await expect(message.getByText("keep.txt")).toBeVisible();
  await expect(message.getByText("drop.txt")).toHaveCount(0);

  // after a reload the server's copy agrees
  await page.reload();
  const reloaded = page.getByTestId("message").filter({ hasText: "Two files" });
  await expect(reloaded.getByText("keep.txt")).toBeVisible();
  await expect(reloaded.getByText("drop.txt")).toHaveCount(0);
});

test("escape cancels an edit after removing the only image", async ({ page }) => {
  await signedInUser(page);
  await page.getByRole("button", { name: "Add a guild" }).click();
  await page.getByLabel("Guild name").fill(`Image ${Date.now().toString(36)}`);
  await page.getByRole("button", { name: "Create guild" }).click();
  await expect(page.getByTestId("connection-status")).toHaveText("Online");

  // a 1x1 PNG, sent with no text
  const png = Buffer.from(
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==",
    "base64",
  );
  await page.locator('input[type="file"]').setInputFiles({ name: "dot.png", mimeType: "image/png", buffer: png });
  await expect(page.getByRole("button", { name: "Remove dot.png" })).toBeVisible();
  await page.getByLabel("Message #general").press("Enter");
  const message = page.getByTestId("message").filter({ has: page.getByRole("img", { name: "dot.png" }) });
  await expect(message).toBeVisible();

  await message.hover();
  await page.getByRole("button", { name: "Edit", exact: true }).click();
  await message.getByRole("button", { name: "Remove dot.png" }).click();
  await expect(page.getByText("delete it instead")).toBeVisible();
  await page.keyboard.press("Enter"); // an empty message cannot be saved
  await expect(page.getByLabel("Edit message")).toBeVisible();
  await page.keyboard.press("Escape");
  await expect(page.getByLabel("Edit message")).toHaveCount(0);
  await expect(message.getByRole("img", { name: "dot.png" })).toBeVisible();
});

test("arrow up in an empty composer edits my last message", async ({ page }) => {
  await signedInUser(page);
  await page.getByRole("button", { name: "Add a guild" }).click();
  await page.getByLabel("Guild name").fill(`Arrow ${Date.now().toString(36)}`);
  await page.getByRole("button", { name: "Create guild" }).click();
  await expect(page.getByTestId("connection-status")).toHaveText("Online");

  const composer = page.getByLabel("Message #general");
  for (const text of ["first message", "second message"]) {
    await composer.fill(text);
    await composer.press("Enter");
    await expect(page.getByRole("article", { name: new RegExp(`: ${text}$`) })).toBeVisible();
  }

  // with text in the composer, arrow up just moves the caret
  await composer.fill("draft");
  await composer.press("ArrowUp");
  await expect(page.getByLabel("Edit message")).toHaveCount(0);
  await composer.fill("");

  await composer.press("ArrowUp");
  const box = page.getByLabel("Edit message");
  await expect(box).toBeFocused();
  await expect(box).toHaveValue("second message");
  await box.fill("second message, fixed");
  await box.press("Enter");
  await expect(page.getByRole("article", { name: /: second message, fixed$/ }).getByText("(edited)")).toBeVisible();
  await expect(composer).toBeFocused();

  // escape leaves an edit unchanged and also hands the keyboard back
  await composer.press("ArrowUp");
  await page.getByLabel("Edit message").press("Escape");
  await expect(page.getByLabel("Edit message")).toHaveCount(0);
  await expect(composer).toBeFocused();
});
