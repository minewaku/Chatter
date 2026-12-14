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

  // the owner edits their message; the member sees the change
  await page.getByTestId("message").filter({ hasText: "Hello from the owner" }).hover();
  await page.getByRole("button", { name: "Edit", exact: true }).click();
  await page.getByLabel("Edit message").fill("Hello, edited");
  await page.getByLabel("Edit message").press("Enter");
  await expect(member.getByText("Hello, edited")).toBeVisible();
  await expect(member.getByText("(edited)")).toBeVisible();
  await page.screenshot(shot("messages"));

  // the owner may delete the member's message
  await reply.hover();
  await page.getByRole("button", { name: "Delete", exact: true }).click();
  await page.getByRole("alertdialog").getByRole("button", { name: "Delete" }).click();
  await expect(member.getByTestId("message").filter({ hasText: "Hi back" })).toHaveCount(0);
  await memberContext.close();
});
