import { type MouseEvent, type PointerEvent, useEffect, useRef } from "react";

const HOLD_MS = 450;
const SLOP_PX = 10;

/**
 * Holding a finger still on the element, or the browser's own "open the menu" gesture (long press on Android, right
 * click). Links and form fields keep the browser's menu. Spread the result on the element; without a handler it is empty.
 */
export function useLongPress(onLongPress: (() => void) | undefined) {
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);
  const from = useRef({ x: 0, y: 0 });
  /** The hold has opened something: the click that ends it must not press the button under the finger. */
  const held = useRef(false);
  useEffect(() => () => clearTimeout(timer.current), []);
  if (!onLongPress) return {};

  const cancel = () => clearTimeout(timer.current);
  const own = (e: MouseEvent) =>
    // React also bubbles events of dialogs rendered from inside the element
    !e.currentTarget.contains(e.target as Node) || !!(e.target as Element).closest("a, input, textarea");
  return {
    onPointerDown: (e: PointerEvent) => {
      held.current = false;
      cancel();
      if (e.pointerType !== "touch" || !e.isPrimary || own(e)) return;
      from.current = { x: e.clientX, y: e.clientY };
      timer.current = setTimeout(() => {
        held.current = true;
        onLongPress();
      }, HOLD_MS);
    },
    onPointerMove: (e: PointerEvent) => {
      if (Math.hypot(e.clientX - from.current.x, e.clientY - from.current.y) > SLOP_PX) cancel();
    },
    onPointerUp: cancel,
    onPointerCancel: cancel, // the list started to scroll
    onContextMenu: (e: MouseEvent) => {
      if (own(e)) return;
      e.preventDefault();
      cancel();
      if (held.current) return;
      held.current = true;
      onLongPress();
    },
    onClickCapture: (e: MouseEvent) => {
      if (!held.current || !e.currentTarget.contains(e.target as Node)) return;
      held.current = false;
      e.preventDefault();
      e.stopPropagation();
    },
  };
}
