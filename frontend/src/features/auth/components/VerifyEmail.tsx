import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import { Check, Mail } from "lucide-react";
import { useForm } from "react-hook-form";
import { useLocation } from "react-router";
import { paths } from "@/shared/paths";
import { ApiRequestError } from "@/shared/api/errors";
import { Button } from "@/shared/ui/button";
import { AuthFooter, AuthHeading } from "@/shared/ui/auth-heading";
import { resendVerification } from "../api";
import { emailOnlySchema, type EmailOnlyValues } from "../schemas";
import type { RegisteredState } from "./RegisterForm";
import { FormAlert } from "@/shared/ui/form-field";
import { AuthField } from "./AuthField";

/** "Check your inbox" plus a resend form, shown after registering. The mailed link lands on `ConfirmVerification`. */
export function VerifyEmail() {
  return <CheckInbox />;
}

function InboxTile() {
  return (
    <span className="bg-info text-ink flex size-16 -rotate-6 items-center justify-center rounded-[1.25rem] max-md:size-14 max-md:rounded-[1.125rem]">
      <Mail className="size-7.5" strokeWidth={2.2} aria-hidden />
    </span>
  );
}

function CheckInbox() {
  const state = useLocation().state as RegisteredState | null;
  return (
    <>
      <InboxTile />
      <AuthHeading title="Verify your email">
        {state?.email ? (
          state.verificationMailSent ? (
            <>
              We sent a link to <strong className="text-foreground">{state.email}</strong>. Open it, then sign in.
            </>
          ) : (
            <>
              We could not send the link to <strong className="text-foreground">{state.email}</strong> yet. Send it
              again below.
            </>
          )
        ) : (
          "Open the link we sent to your inbox, then sign in."
        )}
      </AuthHeading>
      <div className="bg-border h-px" />
      <ResendForm email={state?.email} />
      <SignInFooter />
    </>
  );
}

export function ResendForm({ email = "" }: { email?: string }) {
  const form = useForm<EmailOnlyValues>({ resolver: zodResolver(emailOnlySchema), defaultValues: { email } });
  const resend = useMutation({ mutationFn: (values: EmailOnlyValues) => resendVerification(values.email) });
  const tooOften = resend.error instanceof ApiRequestError && resend.error.code === "too_many_attempts";

  return (
    <form className="grid gap-4" noValidate onSubmit={form.handleSubmit((values) => resend.mutate(values))}>
      <FormAlert
        message={
          resend.isError ? (tooOften ? "Asked too often. Wait a bit first." : "Could not send. Try again.") : undefined
        }
      />
      {resend.isSuccess && (
        <p
          role="status"
          className="bg-success-surface text-primary flex items-center gap-2.5 rounded-xl px-3.5 py-3 text-sm font-semibold"
        >
          <Check className="size-4.5 shrink-0" strokeWidth={2.6} aria-hidden />
          If the address needs verifying, a new link is on its way.
        </p>
      )}
      <AuthField
        id="resend-email"
        label="Email"
        type="email"
        autoComplete="email"
        error={form.formState.errors.email?.message}
        {...form.register("email")}
      />
      <Button
        type="submit"
        variant="info-outline"
        size="lg"
        className="w-full max-md:h-12.5"
        disabled={resend.isPending}
      >
        Send a new link
      </Button>
    </form>
  );
}

function SignInFooter() {
  return <AuthFooter question="Verified?" to={paths.login} action="Sign in" />;
}
