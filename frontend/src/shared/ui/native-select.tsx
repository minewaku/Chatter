import type { ComponentProps } from "react";
import { cn } from "@/shared/lib/utils";

/** The browser's own `<select>`, styled like the inputs. */
export function NativeSelect({ className, ...props }: ComponentProps<"select">) {
  return (
    <select
      data-slot="native-select"
      className={cn(
        "border-input bg-background text-ui focus-visible:border-primary focus-visible:shadow-focus [&>option]:bg-popover max-md:select-chevron h-11.5 w-full min-w-0 rounded-lg border-2 px-3 outline-none max-md:h-12.5 max-md:rounded-xl max-md:text-base",
        className,
      )}
      {...props}
    />
  );
}
