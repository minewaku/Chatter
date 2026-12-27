import { clsx, type ClassValue } from "clsx";
import { extendTailwindMerge } from "tailwind-merge";

// tailwind-merge has to know the token names of index.css, or it takes `text-ui` for a text color and drops one of two.
const twMerge = extendTailwindMerge({
  extend: {
    theme: {
      text: ["ui"],
      radius: ["shell", "dialog", "squircle"],
      shadow: ["pop-primary", "pop-primary-lg", "pop-destructive", "focus", "popover", "dialog", "sheet"],
    },
  },
});

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs));
}
