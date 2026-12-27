import { type TouchEvent, useRef } from "react";

const MIN_PX = 60;
const MAX_MS = 600;

/** Whether something between the touched element and `root` scrolls sideways itself, such as a code block. */
function scrollsSideways(target: Element, root: Element) {
  for (let el: Element | null = target; el && el !== root; el = el.parentElement)
    if (el.scrollWidth > el.clientWidth && /auto|scroll/.test(getComputedStyle(el).overflowX)) return true;
  return false;
}

/** Quick sideways swipes on a touch screen. Spread the result on the element. */
export function useSwipe({ onLeft, onRight }: { onLeft?: () => void; onRight?: () => void }) {
  const start = useRef<{ x: number; y: number; at: number } | undefined>(undefined);
  return {
    onTouchStart: (e: TouchEvent) => {
      const touch = e.touches[0];
      const inside = e.currentTarget.contains(e.target as Node); // not from a dialog opened in here
      start.current =
        touch && inside && e.touches.length === 1 && !scrollsSideways(e.target as Element, e.currentTarget)
          ? { x: touch.clientX, y: touch.clientY, at: e.timeStamp }
          : undefined;
    },
    onTouchEnd: (e: TouchEvent) => {
      const from = start.current;
      const touch = e.changedTouches[0];
      start.current = undefined;
      if (!from || !touch || e.timeStamp - from.at > MAX_MS) return;
      const dx = touch.clientX - from.x;
      if (Math.abs(dx) < MIN_PX || Math.abs(dx) < 2 * Math.abs(touch.clientY - from.y)) return;
      if (dx > 0) onRight?.();
      else onLeft?.();
    },
  };
}
