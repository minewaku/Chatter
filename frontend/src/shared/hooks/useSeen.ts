import { useEffect, useState } from "react";

/** The nearest ancestor that scrolls vertically (a ScrollArea viewport, for example); null means the page itself. */
function scrollParent(element: Element): Element | null {
  for (let node = element.parentElement; node; node = node.parentElement) {
    const { overflowY } = getComputedStyle(node);
    if (overflowY === "auto" || overflowY === "scroll") return node;
  }
  return null;
}

type Shared = { observer: IntersectionObserver; onSeen: Map<Element, () => void> };

/** One observer per scroll container and margin, shared by every element in it (a list may have a thousand rows). */
const observers = new Map<string, WeakMap<Element, Shared>>();

function watch(element: Element, rootMargin: string, onSeen: () => void): () => void {
  const root = scrollParent(element);
  const key = root ?? document.documentElement;
  let byRoot = observers.get(rootMargin);
  if (!byRoot) observers.set(rootMargin, (byRoot = new WeakMap()));
  let shared = byRoot.get(key);
  if (!shared) {
    const callbacks = new Map<Element, () => void>();
    const observer = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) {
          if (!entry.isIntersecting) continue;
          const callback = callbacks.get(entry.target);
          callbacks.delete(entry.target);
          observer.unobserve(entry.target);
          callback?.();
        }
      },
      { root, rootMargin },
    );
    shared = { observer, onSeen: callbacks };
    byRoot.set(key, shared);
  }
  const { observer, onSeen: callbacks } = shared;
  callbacks.set(element, onSeen);
  observer.observe(element);
  return () => {
    callbacks.delete(element);
    observer.unobserve(element);
  };
}

/**
 * True once the element has come within `ahead` pixels of the visible part of its scroll container, and from then on.
 * Lists use it to load a row's data only when the row is about to be seen. Attach the returned callback as `ref`.
 */
export function useSeen<T extends Element>(ahead = 400): [(element: T | null) => void, boolean] {
  const [element, setElement] = useState<T | null>(null);
  const [seen, setSeen] = useState(false);
  useEffect(() => {
    if (!element || seen) return;
    return watch(element, `${ahead}px 0px`, () => setSeen(true));
  }, [element, seen, ahead]);
  return [setElement, seen];
}
