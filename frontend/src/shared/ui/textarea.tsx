import * as React from "react";
import { cn } from "@/shared/lib/utils";

function Textarea({ className, ...props }: React.ComponentProps<"textarea">) {
  return (
    <textarea
      data-slot="textarea"
      className={cn(
        "border-input bg-background text-ui placeholder:text-faint-foreground focus-visible:border-primary focus-visible:shadow-focus aria-invalid:border-destructive flex field-sizing-content min-h-18 w-full resize-none rounded-lg border-2 px-3.5 py-3 leading-snug transition-[color,box-shadow] outline-none disabled:cursor-not-allowed disabled:opacity-50 aria-invalid:shadow-none max-md:rounded-xl max-md:text-base max-md:leading-[1.4]",
        className,
      )}
      {...props}
    />
  );
}

export { Textarea };
