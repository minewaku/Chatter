/// <reference lib="dom" />
// page.evaluate callbacks run in the browser
import { expect, type Page, test } from "@playwright/test";
import { signedInUser } from "./support/auth";

const shot = (name: string) => ({ path: `e2e/screenshots/${name}.png` });

/** A wide PNG drawn in the browser, larger than any slot allows. */
async function widePng(page: Page, width: number, height: number): Promise<Buffer> {
  const base64 = await page.evaluate(
    async ([w, h]) => {
      const canvas = new OffscreenCanvas(w, h);
      const context = canvas.getContext("2d")!;
      const gradient = context.createLinearGradient(0, 0, w, h);
      gradient.addColorStop(0, "#c6ff3d");
      gradient.addColorStop(1, "#7b61ff");
      context.fillStyle = gradient;
      context.fillRect(0, 0, w, h);
      const bytes = new Uint8Array(await (await canvas.convertToBlob({ type: "image/png" })).arrayBuffer());
      let text = "";
      for (const byte of bytes) text += String.fromCharCode(byte);
      return btoa(text);
    },
    [width, height],
  );
  return Buffer.from(base64, "base64");
}

/** Waits until the image at `src` has loaded and answers its real size. */
async function naturalSize(page: Page, selector: string) {
  await expect
    .poll(
      () =>
        page
          .locator(selector)
          .first()
          .evaluate((img: HTMLImageElement) => img.complete && img.naturalWidth),
      // read from storage right after the upload, which is slow when every worker is busy
      { timeout: 20_000 },
    )
    .toBeGreaterThan(0);
  return page
    .locator(selector)
    .first()
    .evaluate((img: HTMLImageElement) => ({ width: img.naturalWidth, height: img.naturalHeight }));
}

test("avatar and banner are cropped, zoomed and scaled before upload", async ({ page }) => {
  await signedInUser(page);
  await page.getByRole("button", { name: "Settings" }).click();
  const png = await widePng(page, 3000, 1200);

  // avatar: a square, at most 1024 pixels
  await page
    .getByTestId("profile-avatar-input")
    .setInputFiles({ name: "wide.png", mimeType: "image/png", buffer: png });
  const crop = page.getByRole("dialog", { name: "Crop your avatar" });
  await expect(crop).toBeVisible();
  // at 1.0x the frame reaches the image's edges: as tall as the (wide) image, no gap
  const frameGap = async () => {
    const frame = await crop.locator(".reactEasyCrop_CropArea").boundingBox();
    const media = await crop.locator(".reactEasyCrop_Image").boundingBox();
    return frame && media ? Math.abs(frame.height - media.height) : Infinity;
  };
  // decoding the large image can take a while when every worker is busy
  await expect.poll(frameGap, { timeout: 15_000 }).toBeLessThan(1);
  await page.screenshot(shot("crop-avatar-1x"));
  await crop.getByRole("button", { name: "Zoom in" }).click();
  await expect(crop.getByRole("slider", { name: "Zoom" })).toHaveValue("1.25");
  await crop.getByRole("slider", { name: "Zoom" }).fill("2");
  await expect(crop.getByText("2.0×")).toBeVisible();
  await page.screenshot(shot("crop-avatar"));
  await crop.getByRole("button", { name: "Apply" }).click();
  await expect(crop).toHaveCount(0);
  await expect(page.getByRole("button", { name: "Change" }).first()).toBeVisible({ timeout: 20_000 });
  const avatar = await naturalSize(page, '[role="dialog"] img[src*="avatar"]');
  expect(avatar.width).toBe(avatar.height);
  expect(avatar.width).toBeLessThanOrEqual(1024);

  // banner: 5:2, at most 2048 wide
  await page
    .getByTestId("profile-banner-input")
    .setInputFiles({ name: "wide.png", mimeType: "image/png", buffer: png });
  const bannerCrop = page.getByRole("dialog", { name: "Crop your banner" });
  await bannerCrop.getByRole("button", { name: "Apply" }).click();
  await expect(bannerCrop).toHaveCount(0);
  await expect(page.getByTestId("profile-banner-preview")).toHaveAttribute("style", /url/, { timeout: 20_000 });
  const url = await page
    .getByTestId("profile-banner-preview")
    .evaluate((el: HTMLElement) => /url\("(.*)"\)/.exec(el.style.backgroundImage)?.[1] ?? "");
  const banner = await page.evaluate(async (src) => {
    const img = new Image();
    img.src = src;
    await img.decode();
    return { width: img.naturalWidth, height: img.naturalHeight };
  }, url);
  expect(banner.width).toBe(2048);
  expect(Math.abs(banner.width / banner.height - 5 / 2)).toBeLessThan(0.02);
});

test("cancelling the crop uploads nothing", async ({ page }) => {
  await signedInUser(page);
  await page.getByRole("button", { name: "Settings" }).click();
  const png = await widePng(page, 400, 200);
  await page
    .getByTestId("profile-avatar-input")
    .setInputFiles({ name: "wide.png", mimeType: "image/png", buffer: png });
  const crop = page.getByRole("dialog", { name: "Crop your avatar" });
  await crop.getByRole("button", { name: "Cancel" }).click();
  await expect(crop).toHaveCount(0);
  // the profile dialog is still open and still offers a first upload
  await expect(page.getByRole("dialog", { name: "Settings" })).toBeVisible();
  await expect(page.getByRole("button", { name: "Upload" }).first()).toBeVisible();
});
