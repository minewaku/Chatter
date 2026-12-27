import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import { ArrowRight, Check } from "lucide-react";
import { useForm } from "react-hook-form";
import { ApiRequestError } from "@/shared/api/errors";
import { Button } from "@/shared/ui/button";
import { FormAlert } from "@/shared/ui/form-field";
import { requestPasswordReset } from "../api";
import { emailOnlySchema, type EmailOnlyValues } from "../schemas";
import { AuthField } from "./AuthField";

/** Asks for a reset link. The answer never says whether the address has an account. */
export function ForgotPasswordForm() {
  const form = useForm<EmailOnlyValues>({ resolver: zodResolver(emailOnlySchema), defaultValues: { email: "" } });
  const request = useMutation({ mutationFn: (values: EmailOnlyValues) => requestPasswordReset(values.email) });
  const tooOften = request.error instanceof ApiRequestError && request.error.code === "too_many_attempts";

  return (
    <form
      className="grid gap-5 max-md:gap-4.5"
      noValidate
      onSubmit={form.handleSubmit((values) => request.mutate(values))}
    >
      <FormAlert
        message={
          request.isError ? (tooOften ? "Asked too often. Wait a bit first." : "Could not send. Try again.") : undefined
        }
      />
      {request.isSuccess && (
        <p
          role="status"
          className="bg-success-surface text-primary flex items-center gap-2.5 rounded-xl px-3.5 py-3 text-sm font-semibold"
        >
          <Check className="size-4.5 shrink-0" strokeWidth={2.6} aria-hidden />
          If that address has an active account, a link is on its way. It works for 1 hour.
        </p>
      )}
      <AuthField
        id="forgot-email"
        label="Email"
        type="email"
        autoComplete="email"
        error={form.formState.errors.email?.message}
        {...form.register("email")}
      />
      <Button type="submit" size="xl" className="mt-1 w-full max-md:mt-0" disabled={request.isPending}>
        {request.isPending ? "Sending…" : "Send reset link"}
        <ArrowRight className="size-4.5" strokeWidth={2.6} aria-hidden />
      </Button>
    </form>
  );
}
