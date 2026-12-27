import * as React from "react";
import { cva, type VariantProps } from "class-variance-authority";
import { cn } from "@/shared/lib/utils";
import { Slot } from "radix-ui";

const buttonVariants = cva(
  "inline-flex shrink-0 items-center justify-center gap-2 rounded-lg text-sm font-semibold whitespace-nowrap transition-all outline-none focus-visible:ring-[3px] focus-visible:ring-ring/60 disabled:pointer-events-none disabled:opacity-50 [&_svg]:pointer-events-none [&_svg]:shrink-0 [&_svg:not([class*='size-'])]:size-4",
  {
    variants: {
      variant: {
        default: "bg-primary font-bold text-primary-foreground shadow-pop-primary hover:brightness-110",
        destructive: "bg-destructive font-bold text-destructive-foreground shadow-pop-destructive hover:brightness-110",
        outline: "border-2 border-input bg-transparent text-foreground hover:bg-accent",
        secondary: "bg-input text-secondary-foreground hover:bg-outline-strong",
        info: "bg-info font-bold text-ink hover:brightness-110",
        "info-outline": "border-2 border-info bg-transparent font-bold text-info hover:bg-info/10",
        "destructive-outline":
          "border-2 border-destructive bg-transparent font-bold text-pink-soft hover:bg-destructive/10",
        "owner-outline": "border-2 border-owner bg-transparent font-bold text-owner-soft hover:bg-owner/10",
        ghost: "text-label-foreground hover:bg-accent hover:text-foreground",
        link: "text-info underline-offset-4 hover:underline",
      },
      size: {
        default: "h-10 px-4 has-[>svg]:px-3.5",
        xs: "h-6 gap-1 rounded-sm px-2 text-xs has-[>svg]:px-1.5 [&_svg:not([class*='size-'])]:size-3",
        sm: "h-9 gap-1.5 rounded-md px-3.5 has-[>svg]:px-3",
        lg: "h-12 rounded-xl px-5 text-ui has-[>svg]:px-4",
        xl: "h-13 rounded-xl px-6 text-base",
        icon: "size-9",
        "icon-xs": "size-7 rounded-sm [&_svg:not([class*='size-'])]:size-3.5",
        "icon-sm": "size-8.5 rounded-md",
        "icon-lg": "size-10",
      },
    },
    // the tallest primary button stands a little higher
    compoundVariants: [{ variant: "default", size: "xl", className: "shadow-pop-primary-lg" }],
    defaultVariants: {
      variant: "default",
      size: "default",
    },
  },
);

/** The full-width button of phone forms and sheets; nothing changes from 768 px up. */
const phoneButtonClass = "max-md:h-12.5 max-md:w-full max-md:rounded-xl max-md:text-base max-md:font-bold";

function Button({
  className,
  variant = "default",
  size = "default",
  asChild = false,
  ...props
}: React.ComponentProps<"button"> &
  VariantProps<typeof buttonVariants> & {
    asChild?: boolean;
  }) {
  const Comp = asChild ? Slot.Root : "button";

  return (
    <Comp
      data-slot="button"
      data-variant={variant}
      data-size={size}
      className={cn(buttonVariants({ variant, size, className }))}
      {...props}
    />
  );
}

export { Button, buttonVariants, phoneButtonClass };
