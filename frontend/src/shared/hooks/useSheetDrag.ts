import { type PointerEvent, useRef } from "react";
import { isPhone } from "./useIsPhone";

/** Dragged this far down, or flicked, the sheet closes; less and it springs back. */
const CLOSE_AFTER_PX = 90;
const FLICK_PX_PER_MS = 0.6;

/**
 * Drag down to close a bottom sheet. Spread the result on the sheet; a drag starts on anything marked
 * `data-sheet-drag` (the handle, the header), so the content below keeps its own scrolling.
 */
export function useSheetDrag(close: () => void) {
  const drag = useRef<{ id: number; y: number; at: number } | undefined>(undefined);

  const end = (e: PointerEvent<HTMLElement>, cancelled: boolean) => {
    const start = drag.current;
    if (!start || start.id !== e.pointerId) return;
    drag.current = undefined;
    const sheet = e.currentTarget;
    const moved = e.clientY - start.y;
    const fast = moved > 20 && moved / Math.max(1, e.timeStamp - start.at) > FLICK_PX_PER_MS;
    // a closing sheet slides on from where it was let go
    if (!cancelled && (moved > CLOSE_AFTER_PX || fast)) return close();
    sheet.style.transition = "transform 150ms";
    sheet.style.transform = "";
  };

  return {
    onPointerDown: (e: PointerEvent<HTMLElement>) => {
      const target = e.target as Element;
      if (!isPhone() || !e.isPrimary || e.button !== 0) return;
      if (!target.closest("[data-sheet-drag]") || target.closest("button, a, input, textarea, select")) return;
      drag.current = { id: e.pointerId, y: e.clientY, at: e.timeStamp };
      e.currentTarget.setPointerCapture(e.pointerId);
      e.currentTarget.style.transition = "none";
    },
    onPointerMove: (e: PointerEvent<HTMLElement>) => {
      if (drag.current?.id !== e.pointerId) return;
      e.currentTarget.style.transform = `translateY(${Math.max(0, e.clientY - drag.current.y)}px)`;
    },
    onPointerUp: (e: PointerEvent<HTMLElement>) => end(e, false),
    onPointerCancel: (e: PointerEvent<HTMLElement>) => end(e, true),
  };
}
