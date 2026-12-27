import { useSyncExternalStore } from "react";

/** The same edge as Tailwind's `max-md:`: the phone layout ends where the desktop one starts, at 768 px. */
const phone = window.matchMedia("(width < 48rem)");

export const isPhone = () => phone.matches;

function subscribe(onChange: () => void) {
  phone.addEventListener("change", onChange);
  return () => phone.removeEventListener("change", onChange);
}

/** For differences CSS cannot make (another component, another key binding); looks alone use `max-md:` classes. */
export function useIsPhone() {
  return useSyncExternalStore(subscribe, isPhone);
}
