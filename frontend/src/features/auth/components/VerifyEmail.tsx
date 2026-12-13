import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery } from "@tanstack/react-query";
import { useForm } from "react-hook-form";
import { Link, useLocation, useSearchParams } from "react-router";
import { paths } from "@/shared/paths";
import { ApiRequestError } from "@/shared/api/errors";
import { Button } from "@/shared/ui/button";
import { CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from "@/shared/ui/card";
import { confirmVerification, resendVerification } from "../api";
import { resendSchema, type ResendValues } from "../schemas";
import type { RegisteredState } from "./RegisterForm";
import { FormAlert, FormField } from "@/shared/ui/form-field";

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
      <CardHeader>
        <CardTitle>
          {result.isPending ? "Verifying…" : result.isSuccess ? "Email verified" : "Verification failed"}
        </CardTitle>
        <CardDescription>
          {result.isPending
            ? "One moment."
            : result.isSuccess
              ? "You can sign in now."
              : failed
                ? "This link is invalid or has expired. Send yourself a new one below."
                : "Something went wrong. Try the link again."}
        </CardDescription>
      </CardHeader>
      {result.isError && <ResendForm />}
      <SignInFooter />
    </>
  );
}

function CheckInbox() {
  const state = useLocation().state as RegisteredState | null;
  return (
    <>
      <CardHeader>
        <CardTitle>Verify your email</CardTitle>
        <CardDescription>
          {state?.email
            ? state.verificationMailSent
              ? `We sent a link to ${state.email}. Open it, then sign in.`
              : `We could not send the link to ${state.email} yet. Send it again below.`
            : "Open the link we sent to your inbox, then sign in."}
        </CardDescription>
      </CardHeader>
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
    <CardContent>
      <form className="grid gap-4" noValidate onSubmit={form.handleSubmit((values) => resend.mutate(values))}>
        <FormAlert
          message={
            resend.isError
              ? tooOften
                ? "Asked too often. Wait a bit first."
                : "Could not send. Try again."
              : undefined
          }
        />
        {resend.isSuccess && (
          <p role="status" className="text-sm">
            If the address needs verifying, a new link is on its way.
          </p>
        )}
        <FormField
          id="resend-email"
          label="Email"
          type="email"
          autoComplete="email"
          error={form.formState.errors.email?.message}
          {...form.register("email")}
        />
        <Button type="submit" variant="secondary" className="w-full" disabled={resend.isPending}>
          Send a new link
        </Button>
      </form>
    </CardContent>
  );
}

function SignInFooter() {
  return (
    <CardFooter className="text-muted-foreground text-sm">
      Verified?&nbsp;
      <Link to={paths.login} className="text-primary hover:underline">
        Sign in
      </Link>
    </CardFooter>
  );
}
