import * as React from "react";
import { cn } from "@/shared/lib/utils";
import { ChevronLeft, XIcon } from "lucide-react";
import { Dialog as DialogPrimitive } from "radix-ui";

import { isPhone } from "@/shared/hooks/useIsPhone";
import { useSheetDrag } from "@/shared/hooks/useSheetDrag";
import { Button } from "@/shared/ui/button";
import {
  dialogCloseClass,
  dialogDescriptionClass,
  DialogHeading,
  dialogTitleClass,
  phoneSheetClass,
  SheetHandle,
} from "@/shared/ui/dialog-parts";

/** The other phone layout, for dialogs with tabs: the whole screen, with a back button and content that scrolls. */
const phoneScreenClass =
  "max-md:inset-0 max-md:flex max-md:max-h-none max-md:max-w-none max-md:translate-x-0 max-md:translate-y-0 max-md:flex-col max-md:gap-1.5 max-md:overflow-hidden max-md:rounded-none max-md:border-0 max-md:p-0 max-md:data-[state=closed]:slide-out-to-right max-md:data-[state=closed]:zoom-out-100 max-md:data-[state=open]:slide-in-from-right max-md:data-[state=open]:zoom-in-100";

function Dialog({ ...props }: React.ComponentProps<typeof DialogPrimitive.Root>) {
  return <DialogPrimitive.Root data-slot="dialog" {...props} />;
}

function DialogTrigger({ ...props }: React.ComponentProps<typeof DialogPrimitive.Trigger>) {
  return <DialogPrimitive.Trigger data-slot="dialog-trigger" {...props} />;
}

function DialogPortal({ ...props }: React.ComponentProps<typeof DialogPrimitive.Portal>) {
  return <DialogPrimitive.Portal data-slot="dialog-portal" {...props} />;
}

function DialogClose({ ...props }: React.ComponentProps<typeof DialogPrimitive.Close>) {
  return <DialogPrimitive.Close data-slot="dialog-close" {...props} />;
}

function DialogOverlay({ className, ...props }: React.ComponentProps<typeof DialogPrimitive.Overlay>) {
  return (
    <DialogPrimitive.Overlay
      data-slot="dialog-overlay"
      className={cn(
        "data-[state=closed]:animate-out data-[state=closed]:fade-out-0 data-[state=open]:animate-in data-[state=open]:fade-in-0 bg-overlay fixed inset-0 z-50",
        className,
      )}
      {...props}
    />
  );
}

/** `phone` is the layout below 768 px: a sheet at the bottom, or the whole screen for dialogs with tabs. */
function DialogContent({
  className,
  children,
  showCloseButton = true,
  phone = "sheet",
  handleClassName,
  ...props
}: React.ComponentProps<typeof DialogPrimitive.Content> & {
  showCloseButton?: boolean;
  phone?: "sheet" | "screen";
  handleClassName?: string;
}) {
  const closer = React.useRef<HTMLButtonElement>(null);
  const drag = useSheetDrag(() => closer.current?.click());
  const sheet = phone === "sheet";
  return (
    <DialogPortal data-slot="dialog-portal">
      <DialogOverlay />
      <DialogPrimitive.Content
        data-slot="dialog-content"
        data-phone={phone}
        // on a phone the sheet itself gets the focus: a focused field would bring up the keyboard over it
        onOpenAutoFocus={(e) => {
          if (!isPhone()) return;
          e.preventDefault();
          (e.currentTarget as HTMLElement).focus();
        }}
        className={cn(
          "group/dialog bg-card shadow-dialog rounded-dialog data-[state=closed]:animate-out data-[state=closed]:fade-out-0 data-[state=closed]:zoom-out-95 data-[state=open]:animate-in data-[state=open]:fade-in-0 data-[state=open]:zoom-in-95 fixed top-[50%] left-[50%] z-50 grid max-h-[calc(100%-2rem)] w-full max-w-[calc(100%-2rem)] translate-x-[-50%] translate-y-[-50%] gap-5.5 overflow-y-auto border p-7 duration-200 outline-none md:max-w-[32.5rem]",
          sheet ? phoneSheetClass : phoneScreenClass,
          className,
        )}
        {...(sheet && drag)}
        {...props}
      >
        {sheet && <SheetHandle className={handleClassName} />}
        <DialogPrimitive.Close ref={closer} hidden />
        {children}
        {showCloseButton && (
          <DialogPrimitive.Close
            data-slot="dialog-close"
            className={cn(
              dialogCloseClass,
              "absolute top-7 right-7",
              sheet ? "max-md:top-8 max-md:right-5" : "max-md:top-2 max-md:left-1.5 max-md:bg-transparent",
            )}
          >
            <XIcon className={cn("size-4 max-md:size-4.5", !sheet && "max-md:hidden")} />
            {!sheet && <ChevronLeft className="size-6 md:hidden" />}
            <span className="sr-only">Close</span>
          </DialogPrimitive.Close>
        )}
      </DialogPrimitive.Content>
    </DialogPortal>
  );
}

function DialogHeader(props: React.ComponentProps<typeof DialogHeading>) {
  return <DialogHeading data-slot="dialog-header" {...props} />;
}

function DialogFooter({
  className,
  showCloseButton = false,
  children,
  ...props
}: React.ComponentProps<"div"> & {
  showCloseButton?: boolean;
}) {
  return (
    <div
      data-slot="dialog-footer"
      className={cn("flex flex-col-reverse gap-2 max-md:gap-2.5 md:flex-row md:justify-end", className)}
      {...props}
    >
      {children}
      {showCloseButton && (
        <DialogPrimitive.Close asChild>
          <Button variant="outline">Close</Button>
        </DialogPrimitive.Close>
      )}
    </div>
  );
}

function DialogTitle({ className, ...props }: React.ComponentProps<typeof DialogPrimitive.Title>) {
  return <DialogPrimitive.Title data-slot="dialog-title" className={cn(dialogTitleClass, className)} {...props} />;
}

function DialogDescription({ className, ...props }: React.ComponentProps<typeof DialogPrimitive.Description>) {
  return (
    <DialogPrimitive.Description
      data-slot="dialog-description"
      className={cn(dialogDescriptionClass, className)}
      {...props}
    />
  );
}

export {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogOverlay,
  DialogPortal,
  DialogTitle,
  DialogTrigger,
};
