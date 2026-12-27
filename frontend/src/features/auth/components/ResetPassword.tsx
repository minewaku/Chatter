import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { ArrowRight, Check, TimerOff } from "lucide-react";
import { useForm } from "react-hook-form";
import { Link, useSearchParams } from "react-router";
import { ApiRequestError, applyFieldErrors } from "@/shared/api/errors";
import { paths } from "@/shared/paths";
import { AuthFooter, AuthHeading } from "@/shared/ui/auth-heading";
import { Button } from "@/shared/ui/button";
import { FormAlert } from "@/shared/ui/form-field";
import { resetPassword, signOut } from "../api";
import { newPasswordSchema, type NewPasswordValues } from "../schemas";
import { AuthField } from "./AuthField";

const tileClass =
  "flex size-16 -rotate-6 items-center justify-center rounded-[1.25rem] max-md:size-14 max-md:rounded-[1.125rem]";

/** `/reset-password?token=`: where the reset mail's button lands. Nothing happens until the form is sent. */
export function ResetPassword() {
  const token = useSearchParams()[0].get("token");
  const queryClient = useQueryClient();
  const form = useForm<NewPasswordValues>({
    resolver: zodResolver(newPasswordSchema),
    defaultValues: { newPassword: "", repeatPassword: "" },
  });
  const { errors } = form.formState;

  const reset = useMutation({
    mutationFn: (values: NewPasswordValues) => resetPassword({ token: token!, newPassword: values.newPassword }),
    onSuccess: async () => {
      // The reset ended every session, so one that is open in this browser is over too.
      await signOut().catch(() => undefined);
      queryClient.clear();
    },
    onError: (error) => {
      if (error instanceof ApiRequestError) applyFieldErrors(error, ["newPassword"], form.setError);
    },
  });

  const code = reset.error instanceof ApiRequestError ? reset.error.code : undefined;

  if (!token || code === "invalid_or_expired_token") return <DeadLink />;
  if (reset.isSuccess) return <PasswordChanged />;

  return (
    <>
      <AuthHeading title="Choose a new password">You will be signed out everywhere and sign in with it.</AuthHeading>
      <form
        className="grid gap-5 max-md:gap-4.5"
        noValidate
        onSubmit={form.handleSubmit((values) => reset.mutate(values))}
      >
        <FormAlert
          message={reset.isError && code !== "validation_failed" ? "Something went wrong. Try again." : undefined}
        />
        <AuthField
          id="reset-password"
          label="New password"
          type="password"
          autoComplete="new-password"
          error={errors.newPassword?.message}
          {...form.register("newPassword")}
        />
        <AuthField
          id="reset-repeat"
          label="Repeat new password"
          type="password"
          autoComplete="new-password"
          error={errors.repeatPassword?.message}
          {...form.register("repeatPassword")}
        />
        <Button type="submit" size="xl" className="mt-1 w-full max-md:mt-0" disabled={reset.isPending}>
          {reset.isPending ? "Saving…" : "Set new password"}
          <ArrowRight className="size-4.5" strokeWidth={2.6} aria-hidden />
        </Button>
      </form>
    </>
  );
}

function PasswordChanged() {
  return (
    <>
      <span className={`${tileClass} bg-primary text-ink`}>
        <Check className="size-7.5" strokeWidth={2.2} aria-hidden />
      </span>
      <div role="status">
        <AuthHeading title="Password changed">Sign in with your new password.</AuthHeading>
      </div>
      <Button asChild size="lg" className="mt-1.5 w-full max-md:h-12.5">
        <Link to={paths.login}>Sign in</Link>
      </Button>
    </>
  );
}

function DeadLink() {
  return (
    <>
      <span className={`${tileClass} bg-destructive text-ink`}>
        <TimerOff className="size-7.5" strokeWidth={2.2} aria-hidden />
      </span>
      <div role="status">
        <AuthHeading title="This link no longer works">Reset links work once and last 1 hour.</AuthHeading>
      </div>
      <Button asChild size="lg" className="mt-1.5 w-full max-md:h-12.5">
        <Link to={paths.forgotPassword}>Get a new link</Link>
      </Button>
      <AuthFooter question="Remembered it?" to={paths.login} action="Sign in" />
    </>
  );
}
