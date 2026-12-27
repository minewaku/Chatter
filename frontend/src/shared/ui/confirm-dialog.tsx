import { CircleAlert, XIcon } from "lucide-react";
import type { ReactNode } from "react";
import {
  AlertDialog,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/shared/ui/alert-dialog";
import { Button, phoneButtonClass } from "@/shared/ui/button";
import { dialogCloseClass, type DialogTone } from "@/shared/ui/dialog-parts";
import { FormAlert } from "@/shared/ui/form-field";

/**
 * Asks before a destructive action. Stays open while `pending` and shows `error`; the caller closes it on success.
 * `children` go between the description and the buttons (e.g. a reason field).
 */
export function ConfirmDialog({
  open,
  onOpenChange,
  title,
  description,
  confirmLabel,
  pending,
  error,
  onConfirm,
  children,
  icon = <CircleAlert />,
  tone = "destructive",
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  title: string;
  description: ReactNode;
  confirmLabel: string;
  pending?: boolean;
  error?: string;
  onConfirm: () => void;
  children?: ReactNode;
  icon?: ReactNode;
  tone?: DialogTone;
}) {
  return (
    <AlertDialog open={open} onOpenChange={(next) => !pending && onOpenChange(next)}>
      <AlertDialogContent onDismiss={() => !pending && onOpenChange(false)}>
        <button
          type="button"
          aria-label="Close"
          disabled={pending}
          onClick={() => onOpenChange(false)}
          className={`${dialogCloseClass} absolute top-7 right-7 max-md:hidden`}
        >
          <XIcon className="size-4" aria-hidden />
        </button>
        <AlertDialogHeader icon={icon} tone={tone} className="max-md:pr-0">
          <AlertDialogTitle>{title}</AlertDialogTitle>
          <AlertDialogDescription>{description}</AlertDialogDescription>
        </AlertDialogHeader>
        {children}
        <FormAlert message={error} />
        <AlertDialogFooter>
          <AlertDialogCancel
            size="lg"
            disabled={pending}
            className={`${phoneButtonClass} max-md:bg-secondary max-md:border-0`}
          >
            Cancel
          </AlertDialogCancel>
          <Button
            variant="destructive"
            size="lg"
            disabled={pending}
            onClick={onConfirm}
            className={`${phoneButtonClass} max-md:shadow-none ${tone === "warning" ? "max-md:bg-warning" : ""}`}
          >
            {confirmLabel}
          </Button>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}
