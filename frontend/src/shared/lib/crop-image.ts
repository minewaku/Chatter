/** A rectangle in the source image's own pixels, as the cropper reports it. */
export type PixelArea = { x: number; y: number; width: number; height: number };

function loadImage(url: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const image = new Image();
    image.onload = () => resolve(image);
    image.onerror = () => reject(new Error("The image could not be read."));
    image.src = url;
  });
}

/**
 * Cuts `area` out of `file` and scales it so neither side exceeds `maxPixels` (never up). PNG stays PNG; JPEG and WebP
 * are re-encoded at high quality. A browser that cannot write WebP answers PNG, so the file's type follows the blob.
 */
export async function cropImage(file: File, area: PixelArea, maxPixels: number): Promise<File> {
  const url = URL.createObjectURL(file);
  try {
    const image = await loadImage(url);
    const scale = Math.min(1, maxPixels / Math.max(area.width, area.height));
    const width = Math.max(1, Math.round(area.width * scale));
    const height = Math.max(1, Math.round(area.height * scale));
    const canvas = document.createElement("canvas");
    canvas.width = width;
    canvas.height = height;
    const context = canvas.getContext("2d");
    if (!context) throw new Error("The image could not be cropped.");
    context.imageSmoothingQuality = "high";
    context.drawImage(image, area.x, area.y, area.width, area.height, 0, 0, width, height);

    const type = file.type === "image/png" ? "image/png" : file.type === "image/webp" ? "image/webp" : "image/jpeg";
    const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, type, 0.92));
    if (!blob) throw new Error("The image could not be cropped.");
    const extension = blob.type.split("/")[1] === "jpeg" ? "jpg" : blob.type.split("/")[1];
    const name = `${file.name.replace(/\.[^.]*$/, "") || "image"}.${extension}`;
    return new File([blob], name, { type: blob.type });
  } finally {
    URL.revokeObjectURL(url);
  }
}
