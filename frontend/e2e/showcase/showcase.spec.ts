/// <reference lib="dom" />
// page.evaluate callbacks run in the browser
import { mkdirSync } from "node:fs";
import { expect, type Browser, type Page, test } from "@playwright/test";
import sharp from "sharp";
import { register, signIn, verificationToken, type TestUser } from "../support/auth";

// Seeds a small demo world (four people, three guilds, a conversation) and captures the README screenshots and the
// realtime GIF into ../docs/screenshots/. Run it with `npm run screenshots` while the stack is up.

const OUT = "../docs/screenshots";

type Person = { key: string; name: string; bio: string; palette: string[]; page: Page; user: TestUser };

const PEOPLE = [
  {
    key: "linh",
    name: "Linh Tran",
    bio: "Builds things that talk to each other. Coffee first.",
    palette: ["#c6ff3d", "#7b61ff", "#ff3d9a"],
  },
  {
    key: "minh",
    name: "Minh Pham",
    bio: "Backend, Kafka, and too many terminals.",
    palette: ["#3dd6ff", "#1b1f3a", "#c6ff3d"],
  },
  { key: "an", name: "An Nguyen", bio: "Pixels and type.", palette: ["#ff8a3d", "#ff3d9a", "#ffe03d"] },
  { key: "khoa", name: "Khoa Le", bio: "QA. I will find the edge case.", palette: ["#7b61ff", "#3dd6ff", "#0f1222"] },
];

/** Saves a page screenshot, quantized to a palette PNG to keep the repository light. */
async function save(page: Page, name: string) {
  await page.mouse.move(1439, 899); // no hover toolbars in the picture
  // every avatar, icon and attachment has arrived from storage
  await expect
    .poll(() => page.evaluate(() => Array.from(document.images).every((i) => i.complete && i.naturalWidth > 0)), {
      timeout: 30_000,
    })
    .toBe(true);
  await page.waitForTimeout(400);
  const png = await page.screenshot();
  await sharp(png).png({ palette: true, quality: 95, compressionLevel: 9 }).toFile(`${OUT}/${name}.png`);
}

/** Draws an abstract picture in the browser: a gradient and a few soft shapes, or a moodboard with swatches. */
async function picture(
  page: Page,
  spec: { width: number; height: number; palette: string[]; seed: number; kind: "art" | "board" },
): Promise<Buffer> {
  const base64 = await page.evaluate(async ({ width, height, palette, seed, kind }) => {
    let s = seed;
    const rnd = () => ((s = (s * 16807) % 2147483647) - 1) / 2147483646;
    const canvas = new OffscreenCanvas(width, height);
    const c = canvas.getContext("2d")!;
    const g = c.createLinearGradient(0, 0, width, height);
    g.addColorStop(0, kind === "board" ? "#151827" : palette[1]);
    g.addColorStop(1, kind === "board" ? "#0b0d17" : palette[2]);
    c.fillStyle = g;
    c.fillRect(0, 0, width, height);
    if (kind === "art") {
      const unit = Math.min(width, height);
      for (let i = 0; i < 6; i++) {
        c.globalAlpha = 0.55 + rnd() * 0.4;
        c.fillStyle = palette[i % palette.length];
        const x = rnd() * width;
        const y = rnd() * height;
        const r = unit * (0.15 + rnd() * 0.3);
        if (i % 2) {
          c.beginPath();
          c.arc(x, y, r, 0, Math.PI * 2);
          c.fill();
        } else {
          c.save();
          c.translate(x, y);
          c.rotate(rnd() * Math.PI);
          c.beginPath();
          c.roundRect(-r, -r, r * 2, r * 2, r * 0.35);
          c.fill();
          c.restore();
        }
      }
      c.globalAlpha = 1;
    } else {
      await document.fonts.load('700 72px "Space Grotesk"');
      c.fillStyle = "#f4f5fb";
      c.font = '700 72px "Space Grotesk", sans-serif';
      c.fillText("Ink & Volt", 80, 150);
      c.fillStyle = "#9aa0b8";
      c.font = '500 30px "Space Grotesk", sans-serif';
      c.fillText("palette v2 · dark only", 84, 205);
      const swatches = ["#c6ff3d", "#ff3d9a", "#3dd6ff", "#7b61ff", "#ffb23d", "#f4f5fb"];
      swatches.forEach((hex, i) => {
        const x = 80 + i * 240;
        c.fillStyle = hex;
        c.beginPath();
        c.roundRect(x, 280, 200, 260, 28);
        c.fill();
        c.fillStyle = "#9aa0b8";
        c.font = '500 26px "JetBrains Mono", monospace';
        c.fillText(hex.toUpperCase(), x + 8, 590);
      });
      c.fillStyle = "#c6ff3d";
      c.beginPath();
      c.roundRect(80, 660, 300, 84, 18);
      c.fill();
      c.fillStyle = "#0b0d17";
      c.font = '700 32px "Space Grotesk", sans-serif';
      c.fillText("Send", 190, 714);
      c.strokeStyle = "#3b4060";
      c.lineWidth = 3;
      c.beginPath();
      c.roundRect(420, 660, 1060, 84, 18);
      c.stroke();
      c.fillStyle = "#6b7190";
      c.font = '500 30px "Space Grotesk", sans-serif';
      c.fillText("Message #design", 450, 712);
    }
    const bytes = new Uint8Array(await (await canvas.convertToBlob({ type: "image/png" })).arrayBuffer());
    let text = "";
    for (const byte of bytes) text += String.fromCharCode(byte);
    return btoa(text);
  }, spec);
  return Buffer.from(base64, "base64");
}

/** Registers, verifies and signs in a demo user in its own browser context. */
async function person(browser: Browser, spec: (typeof PEOPLE)[number], run: string): Promise<Person> {
  const context = await browser.newContext();
  const page = await context.newPage();
  const user = {
    email: `${spec.key}.${run}@example.test`,
    username: `${spec.key}_${run}`,
    password: "Passw0rd!demo",
  };
  await register(page, user);
  const token = await verificationToken(page.request, user.email);
  expect((await page.request.get(`/api/v1/auth/verification/confirm?token=${encodeURIComponent(token)}`)).ok()).toBe(
    true,
  );
  await signIn(page, user);
  await expect(page.getByRole("navigation", { name: "Guilds" })).toBeVisible({ timeout: 20_000 });
  return { ...spec, page, user };
}

async function setUpProfile(p: Person, withBanner: boolean) {
  const { page } = p;
  await page.getByRole("button", { name: "Settings" }).click();
  const avatar = await picture(page, {
    width: 512,
    height: 512,
    palette: p.palette,
    seed: p.name.length * 97,
    kind: "art",
  });
  await page
    .getByTestId("profile-avatar-input")
    .setInputFiles({ name: "avatar.png", mimeType: "image/png", buffer: avatar });
  await page.getByRole("button", { name: "Apply" }).click();
  await expect(page.locator('[role="dialog"] img[src*="avatar"]').first()).toBeVisible({ timeout: 20_000 });
  if (withBanner) {
    const banner = await picture(page, { width: 2000, height: 800, palette: p.palette, seed: 4242, kind: "art" });
    await page
      .getByTestId("profile-banner-input")
      .setInputFiles({ name: "banner.png", mimeType: "image/png", buffer: banner });
    await page.getByRole("button", { name: "Apply" }).click();
    await expect(page.getByTestId("profile-banner-preview")).toHaveAttribute("style", /url/, { timeout: 20_000 });
  }
  await page.getByLabel("Display name").fill(p.name);
  await page.getByLabel("Bio").fill(p.bio);
  await page.getByRole("button", { name: "Save changes" }).click();
  await expect(page.getByRole("button", { name: "Save changes" })).toBeDisabled();
}

async function createGuild(page: Page, name: string, palette: string[], seed: number) {
  await page.goto("/channels/@me");
  await page.getByRole("button", { name: "Add a guild" }).click();
  await page.getByLabel("Guild name").fill(name);
  await page.getByRole("button", { name: "Create guild" }).click();
  await expect(page.getByTestId("channel-title")).toHaveText("general");
  await page.getByRole("button", { name: "Hide this tip" }).click();
  await page.getByRole("complementary").getByRole("button", { name }).click();
  await page.getByRole("menuitem", { name: "Guild settings" }).click();
  const icon = await picture(page, { width: 512, height: 512, palette, seed, kind: "art" });
  await page.getByTestId("guild-icon-input").setInputFiles({ name: "icon.png", mimeType: "image/png", buffer: icon });
  await page.getByRole("button", { name: "Apply" }).click();
  await expect(page.getByRole("button", { name: "Upload icon" })).toBeVisible({ timeout: 20_000 });
  await page.keyboard.press("Escape");
  return page.url();
}

async function createChannel(page: Page, name: string, topic: string) {
  await page.getByRole("button", { name: "Create channel" }).click();
  await page.getByLabel("Channel name").fill(name);
  await page.getByLabel("Topic").fill(topic);
  await page.getByRole("button", { name: "Create channel" }).last().click();
  await expect(page.getByTestId("channel-title")).toHaveText(name);
}

async function openChannel(page: Page, name: string) {
  await page.getByRole("list", { name: "Channels" }).getByRole("link", { name }).click();
  await expect(page.getByTestId("channel-title")).toHaveText(name);
  await expect(page.getByTestId("connection-status")).toHaveText("Online");
}

/** Sends a message and waits until `watcher` has it, so the conversation keeps its order. */
async function say(
  from: Person,
  channel: string,
  text: string,
  watcher: Page,
  opts: { typed?: boolean; replyTo?: string } = {},
) {
  const page = from.page;
  if (opts.replyTo) {
    await page.getByTestId("message").filter({ hasText: opts.replyTo }).last().hover();
    await page.getByRole("button", { name: "Reply", exact: true }).click();
  }
  const composer = page.getByLabel(`Message #${channel}`);
  if (opts.typed) await composer.pressSequentially(text, { delay: 55 });
  else await composer.fill(text);
  await composer.press("Enter");
  await expect(watcher.getByTestId("message").filter({ hasText: text }).last()).toBeVisible();
}

test("README screenshots and realtime GIF", async ({ browser }) => {
  mkdirSync(OUT, { recursive: true });
  const run = Date.now().toString(36).slice(-5);

  // sign-in page, before anyone exists
  const guest = await browser.newPage();
  await guest.goto("/login");
  await expect(guest.getByRole("button", { name: "Sign in" })).toBeVisible();
  await save(guest, "login");
  await guest.close();

  // one at a time: the gateway throttles registrations from one address
  const people: Person[] = [];
  for (const spec of PEOPLE) people.push(await person(browser, spec, run));
  const [linh, minh, an, khoa] = people;
  await setUpProfile(linh, true);
  await linh.page.keyboard.press("Escape");
  await Promise.all([minh, an, khoa].map((p) => setUpProfile(p, false).then(() => p.page.keyboard.press("Escape"))));

  // three guilds for Linh; the main one gets channels and the others join it
  await createGuild(linh.page, "Weekend Hikes", ["#3dd6ff", "#0f3a2e", "#c6ff3d"], 11);
  await createGuild(linh.page, "Book Club", ["#ffb23d", "#3a1b2e", "#ff3d9a"], 23);
  const studio = await createGuild(linh.page, "Night Owls Studio", ["#c6ff3d", "#1b1f3a", "#7b61ff"], 37);
  await createChannel(linh.page, "design", "Mockups, palettes and pixel nitpicks");
  await createChannel(linh.page, "releases", "What shipped and when");
  await openChannel(linh.page, "general");

  await linh.page.getByRole("complementary").getByRole("button", { name: "Night Owls Studio" }).click();
  await linh.page.getByRole("menuitem", { name: /invite/i }).click();
  await linh.page.getByRole("button", { name: "Create invite link" }).click();
  const link = (await linh.page.getByTestId("new-invite-link").textContent()) ?? "";
  await save(linh.page, "invite");
  await linh.page.keyboard.press("Escape");
  for (const p of [minh, an, khoa]) {
    await p.page.goto(new URL(link).pathname);
    await expect(p.page.getByTestId("channel-title")).toHaveText("general");
  }
  await expect(linh.page.getByTestId("member-row")).toHaveCount(4);

  // #general: the conversation in the hero shot
  const L = linh.page;
  await say(linh, "general", "Hey owls! The new chat client is up on staging 🎉", L);
  await say(minh, "general", "Nice. Socket reconnects survived me killing the gateway twice.", L);
  await say(an, "general", "The lime-on-ink buttons look so good on a big screen", L);
  await say(khoa, "general", "Found one thing: editing a message with no text but an image. Already fixed?", L);
  await say(linh, "general", "Fixed this morning, refresh and try again 🙏", L, {
    replyTo: "editing a message with no text",
  });
  await say(khoa, "general", "Confirmed, all green on my side ✅", L);
  await say(minh, "general", "I'll write the release notes in #releases after lunch", L);

  // #design: an image attachment and a reply
  await openChannel(an.page, "design");
  await openChannel(L, "design");
  const board = await picture(an.page, { width: 1600, height: 820, palette: [], seed: 1, kind: "board" });
  await an.page
    .locator('input[type="file"]')
    .setInputFiles({ name: "palette-v2.png", mimeType: "image/png", buffer: board });
  await expect(an.page.getByRole("button", { name: "Remove palette-v2.png" })).toBeVisible();
  await say(an, "design", "Palette v2 for the dark theme, thoughts?", L);
  await openChannel(minh.page, "design");
  await say(minh, "design", "Lime for primary actions only, pink for anything destructive. Love it.", L, {
    replyTo: "Palette v2",
  });
  await say(linh, "design", "Ship it. Can you export the tokens for the frontend?", L);
  await say(an, "design", "On it, PR in ten minutes", L);
  await expect(L.getByRole("img", { name: "palette-v2.png" })).toBeVisible();
  await expect
    .poll(
      () =>
        L.getByRole("img", { name: "palette-v2.png" }).evaluate((i: HTMLImageElement) =>
          i.complete ? i.naturalWidth : 0,
        ),
      { timeout: 30_000 },
    )
    .toBeGreaterThan(0);
  await save(L, "design");

  // hero: #general with everyone online
  await openChannel(L, "general");
  await save(L, "chat");

  // home, guild settings, profile, account
  await L.goto("/channels/@me");
  await expect(L.getByText("You're in 3 guilds")).toBeVisible();
  await save(L, "home");

  await L.goto(studio);
  await expect(L.getByTestId("channel-title")).toHaveText("general");
  await L.getByRole("complementary").getByRole("button", { name: "Night Owls Studio" }).click();
  await L.getByRole("menuitem", { name: "Guild settings" }).click();
  await L.getByLabel("Description").fill("A small studio that ships after dark.");
  await save(L, "guild-settings");
  await L.keyboard.press("Escape");

  await L.getByRole("button", { name: "Settings" }).click();
  await expect(L.getByTestId("profile-banner-preview")).toHaveAttribute("style", /url/);
  await save(L, "profile");
  await L.getByRole("tab", { name: "Account" }).click();
  await expect(L.getByTestId("account-session").first()).toBeVisible();
  await save(L, "account");
  await L.keyboard.press("Escape");

  // the GIF: Linh watches #general while Minh and Khoa type; frames are screenshots of Linh's window
  await openChannel(minh.page, "general");
  await openChannel(khoa.page, "general");
  await L.mouse.move(1439, 899);
  await L.waitForTimeout(500);
  const frames: { png: Buffer; at: number }[] = [];
  let recording = true;
  const recorder = (async () => {
    while (recording) frames.push({ png: await L.screenshot(), at: Date.now() });
  })();
  await L.waitForTimeout(1200);
  await say(minh, "general", "Release notes are up in #releases, take a look 📝", L, { typed: true });
  await L.waitForTimeout(900);
  await say(khoa, "general", "Reading now. Typing indicators feel instant btw", L, {
    typed: true,
    replyTo: "Release notes are up",
  });
  await L.waitForTimeout(900);
  await say(linh, "general", "That's the single WebSocket doing its job ⚡", L, { typed: true });
  await L.mouse.move(1439, 899);
  await L.waitForTimeout(2500);
  recording = false;
  await recorder;
  await writeGif(frames, `${OUT}/realtime.gif`);
});

/** Encodes the frames as a GIF with their real timing, merging frames that did not change. */
async function writeGif(frames: { png: Buffer; at: number }[], path: string) {
  const kept: { png: Buffer; delay: number }[] = [];
  for (let i = 0; i < frames.length; i++) {
    const delay = (frames[i + 1]?.at ?? frames[i].at + 2500) - frames[i].at;
    const last = kept.at(-1);
    if (last && last.png.equals(frames[i].png)) last.delay += delay;
    else kept.push({ png: frames[i].png, delay });
  }
  const width = 1200;
  const resized = await Promise.all(kept.map((f) => sharp(f.png).resize({ width }).png().toBuffer()));
  await sharp(resized, { join: { animated: true } })
    .gif({ delay: kept.map((f) => Math.max(20, Math.min(f.delay, 4000))), loop: 0, colours: 128, effort: 7 })
    .toFile(path);
}
