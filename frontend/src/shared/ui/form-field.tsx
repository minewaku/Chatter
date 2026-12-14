import { CircleAlert } from "lucide-react";
import type { ComponentProps } from "react";
import { Input } from "@/shared/ui/input";
import { Label } from "@/shared/ui/label";

type Props = ComponentProps<typeof Input> & { id: string; label: string; error?: string };

/** Label, input and its validation message, wired for screen readers. */
export function FormField({ id, label, error, ...input }: Props) {
  const errorId = `${id}-error`;
  return (
    <div className="grid gap-2">
      <Label htmlFor={id}>{label}</Label>
      <Input
        id={id}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? errorId : undefined}
        {...input}
      />
      {error && <FieldError id={errorId}>{error}</FieldError>}
    </div>
  );
}

/** The message under a field that failed validation. */
export function FieldError({ id, children }: { id?: string; children: string }) {
  return (
    <p id={id} className="text-pink-soft flex items-center gap-1.5 text-[0.8125rem] font-semibold">
      <CircleAlert className="size-3.5 shrink-0" aria-hidden />
      {children}
    </p>
  );
}

/** A form-level error (not tied to one field). */
export function FormAlert({ message }: { message?: string }) {
  if (!message) return null;
  return (
    <p
      role="alert"
      className="bg-destructive text-destructive-foreground flex items-start gap-2.5 rounded-xl px-3.5 py-3 text-sm leading-snug font-medium"
    >
      <CircleAlert className="mt-px size-4.5 shrink-0" aria-hidden />
      {message}
    </p>
  );
}
