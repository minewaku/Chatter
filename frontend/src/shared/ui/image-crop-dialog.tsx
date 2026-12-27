import { Crop, ZoomIn, ZoomOut } from "lucide-react";
import { useEffect, useState } from "react";
import Cropper, { type Area } from "react-easy-crop";
import { cropImage } from "@/shared/lib/crop-image";
import { Button, phoneButtonClass } from "@/shared/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { FormAlert } from "@/shared/ui/form-field";

const MIN_ZOOM = 1;
const MAX_ZOOM = 4;
const ZOOM_STEP = 0.25;

/**
 * Crops a picked image before it is uploaded: drag to move, zoom with the slider, the buttons or the mouse wheel. The
 * frame has the given `aspect` (1 for avatars and icons), drawn as a circle when `round`; the result is scaled down so
 * no side exceeds `maxPixels`. Open while `file` is set.
 */
export function ImageCropDialog({
  file,
  aspect,
  round = false,
  maxPixels,
  title,
  onCancel,
  onCrop,
}: {
  file: File | undefined;
  aspect: number;
  round?: boolean;
  maxPixels: number;
  title: string;
  onCancel: () => void;
  onCrop: (cropped: File) => void;
}) {
  const [url, setUrl] = useState<string>();
  const [crop, setCrop] = useState({ x: 0, y: 0 });
  const [zoom, setZoom] = useState(MIN_ZOOM);
  const [area, setArea] = useState<Area>();
  const [working, setWorking] = useState(false);
  const [error, setError] = useState<string>();
  // The cropper measures its box once, when the image loads. While the dialog zooms in it is drawn smaller than it
  // will be, so the frame would stop short of the image's edges: mount the cropper only once the dialog has settled.
  const [settled, setSettled] = useState(false);

  // a new file starts centered and unzoomed
  useEffect(() => {
    if (!file) return;
    const next = URL.createObjectURL(file);
    setUrl(next);
    setCrop({ x: 0, y: 0 });
    setZoom(MIN_ZOOM);
    setArea(undefined);
    setError(undefined);
    setSettled(false);
    // in case no animation runs (reduced motion), longer than the dialog's 200 ms
    const fallback = setTimeout(() => setSettled(true), 300);
    return () => {
      clearTimeout(fallback);
      URL.revokeObjectURL(next);
    };
  }, [file]);

  const zoomBy = (delta: number) => setZoom((z) => Math.min(MAX_ZOOM, Math.max(MIN_ZOOM, z + delta)));

  const apply = async () => {
    if (!file || !area) return;
    setWorking(true);
    try {
      onCrop(await cropImage(file, area, maxPixels));
    } catch {
      setError("The image could not be cropped. Try another file.");
    } finally {
      setWorking(false);
    }
  };

  return (
    <Dialog open={!!file} onOpenChange={(open) => !open && onCancel()}>
      <DialogContent
        className="content-start md:max-w-130"
        onAnimationEnd={(e) => e.target === e.currentTarget && setSettled(true)}
      >
        <DialogHeader icon={<Crop />} tone="info">
          <DialogTitle>{title}</DialogTitle>
          <DialogDescription>Drag to move the image; zoom with the slider or the mouse wheel.</DialogDescription>
        </DialogHeader>
        <div
          className="bg-popover border-border relative h-80 overflow-hidden rounded-xl border"
          data-testid="crop-area"
        >
          {url && settled && (
            <Cropper
              image={url}
              crop={crop}
              zoom={zoom}
              minZoom={MIN_ZOOM}
              maxZoom={MAX_ZOOM}
              aspect={aspect}
              cropShape={round ? "round" : "rect"}
              showGrid={false}
              onCropChange={setCrop}
              onZoomChange={setZoom}
              onCropComplete={(_, pixels) => setArea(pixels)}
            />
          )}
        </div>
        <div className="flex items-center gap-2.5">
          <Button
            type="button"
            variant="ghost"
            size="icon-sm"
            className="max-md:size-11"
            aria-label="Zoom out"
            disabled={zoom <= MIN_ZOOM}
            onClick={() => zoomBy(-ZOOM_STEP)}
          >
            <ZoomOut />
          </Button>
          <input
            type="range"
            aria-label="Zoom"
            min={MIN_ZOOM}
            max={MAX_ZOOM}
            step={0.01}
            value={zoom}
            onChange={(e) => setZoom(Number(e.target.value))}
            className="accent-primary h-1.5 flex-1 cursor-pointer"
          />
          <Button
            type="button"
            variant="ghost"
            size="icon-sm"
            className="max-md:size-11"
            aria-label="Zoom in"
            disabled={zoom >= MAX_ZOOM}
            onClick={() => zoomBy(ZOOM_STEP)}
          >
            <ZoomIn />
          </Button>
          <span className="text-faint-foreground w-10 text-right text-xs tabular-nums">{zoom.toFixed(1)}×</span>
        </div>
        <FormAlert message={error} />
        <DialogFooter>
          <Button
            type="button"
            variant="ghost"
            className={`${phoneButtonClass} max-md:bg-secondary`}
            onClick={onCancel}
          >
            Cancel
          </Button>
          <Button type="button" className={phoneButtonClass} disabled={!area || working} onClick={() => void apply()}>
            {working ? "Cropping…" : "Apply"}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
