import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery } from "@tanstack/react-query";
import { Check, Mail, X } from "lucide-react";
import { useForm } from "react-hook-form";
import { useLocation, useSearchParams } from "react-router";
import { paths } from "@/shared/paths";
import { ApiRequestError } from "@/shared/api/errors";
import { Button } from "@/shared/ui/button";
import { AuthFooter, AuthHeading } from "@/shared/ui/auth-heading";
import { confirmVerification, resendVerification } from "../api";
import { resendSchema, type ResendValues } from "../schemas";
import type { RegisteredState } from "./RegisterForm";
import { FormAlert } from "@/shared/ui/form-field";
import { AuthField } from "./AuthField";

/**
 * With `?token=`: confirms it. Without: "check your inbox" plus a resend form. The mailed link currently points at the
 * gateway (identity-access), so the token branch only runs if that link is ever switched to this route.
 */
export function VerifyEmail() {
  const token = useSearchParams()[0].get("token");
  return token ? <ConfirmToken token={token} /> : <CheckInbox />;
}

function ConfirmToken({ token }: { token: string }) {
  const result = useQuery({
    queryKey: ["verification", token],
    queryFn: () => confirmVerification(token),
    retry: false,
  });
  const failed = result.error instanceof ApiRequestError && result.error.code === "invalid_or_expired_token";

  return (
    <>
      <StatusTile status={result.isPending ? "waiting" : result.isSuccess ? "done" : "failed"} />
      <AuthHeading
        title={result.isPending ? "Verifying…" : result.isSuccess ? "Email verified" : "Verification failed"}
      >
        {result.isPending
          ? "One moment."
          : result.isSuccess
            ? "You can sign in now."
            : failed
              ? "This link is invalid or has expired. Send yourself a new one below."
              : "Something went wrong. Try the link again."}
      </AuthHeading>
      {result.isError && <ResendForm />}
      <SignInFooter />
    </>
  );
}

const tiles = {
  waiting: { icon: Mail, className: "bg-info" },
  done: { icon: Check, className: "bg-primary" },
  failed: { icon: X, className: "bg-destructive" },
};

function StatusTile({ status }: { status: keyof typeof tiles }) {
  const { icon: Icon, className } = tiles[status];
  return (
    <span className={`text-ink flex size-16 -rotate-6 items-center justify-center rounded-[1.25rem] ${className}`}>
      <Icon className="size-7.5" strokeWidth={2.2} aria-hidden />
    </span>
  );
}

function CheckInbox() {
  const state = useLocation().state as RegisteredState | null;
  return (
    <>
      <StatusTile status="waiting" />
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

function ResendForm({ email = "" }: { email?: string }) {
  const form = useForm<ResendValues>({ resolver: zodResolver(resendSchema), defaultValues: { email } });
  const resend = useMutation({ mutationFn: (values: ResendValues) => resendVerification(values.email) });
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
      <Button type="submit" variant="info-outline" size="lg" className="w-full" disabled={resend.isPending}>
        Send a new link
      </Button>
    </form>
  );
}

function SignInFooter() {
  return <AuthFooter question="Verified?" to={paths.login} action="Sign in" />;
}
