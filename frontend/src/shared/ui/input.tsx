import * as React from "react";
import { cn } from "@/shared/lib/utils";

function Input({ className, type, ...props }: React.ComponentProps<"input">) {
  return (
    <input
      type={type}
      data-slot="input"
      className={cn(
        "border-input bg-background text-ui selection:bg-primary selection:text-primary-foreground file:text-foreground placeholder:text-faint-foreground h-11.5 w-full min-w-0 rounded-lg border-2 px-3.5 transition-[color,box-shadow] outline-none file:border-0 file:bg-transparent file:text-sm file:font-medium disabled:pointer-events-none disabled:cursor-not-allowed disabled:opacity-50",
        "focus-visible:border-primary focus-visible:shadow-focus",
        "aria-invalid:border-destructive aria-invalid:shadow-none",
        className,
      )}
      {...props}
    />
  );
}

export { Input };
