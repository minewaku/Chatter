import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import { ArrowRight } from "lucide-react";
import { useForm } from "react-hook-form";
import { Link, useLocation, useNavigate } from "react-router";
import { paths } from "@/shared/paths";
import { ApiRequestError, applyFieldErrors } from "@/shared/api/errors";
import { Button } from "@/shared/ui/button";
import { authenticate } from "../api";
import { signInSchema, type SignInValues } from "../schemas";
import { FormAlert } from "@/shared/ui/form-field";
import { AuthField } from "./AuthField";

const messages: Record<string, string> = {
  authentication_failed: "Wrong email or password, or the email is not verified yet.",
  too_many_attempts: "Too many attempts. Wait a moment and try again.",
  service_unavailable: "Sign-in is unavailable right now. Try again shortly.",
};

export function SignInForm() {
  const navigate = useNavigate();
  const from = (useLocation().state as { from?: string } | null)?.from;
  const form = useForm<SignInValues>({
    resolver: zodResolver(signInSchema),
    defaultValues: { email: "", password: "" },
  });
  const { errors } = form.formState;

  const signIn = useMutation({
    mutationFn: authenticate,
    onSuccess: () => navigate(from ?? paths.home, { replace: true }),
    onError: (error) => {
      if (error instanceof ApiRequestError) applyFieldErrors(error, ["email", "password"], form.setError);
    },
  });

  const formError = signIn.error instanceof ApiRequestError ? messages[signIn.error.code] : undefined;

  return (
    <form
      className="grid gap-5 max-md:gap-4.5"
      noValidate
      onSubmit={form.handleSubmit((values) => signIn.mutate(values))}
    >
      <FormAlert message={signIn.isError ? (formError ?? "Something went wrong. Try again.") : undefined} />
      <AuthField
        id="login-email"
        label="Email"
        type="email"
        autoComplete="email"
        error={errors.email?.message}
        {...form.register("email")}
      />
      <AuthField
        id="login-password"
        label="Password"
        type="password"
        autoComplete="current-password"
        error={errors.password?.message}
        {...form.register("password")}
      />
      <Link
        to={paths.forgotPassword}
        className="text-pink-soft max-md:text-info -mt-2 justify-self-start text-sm font-bold hover:underline max-md:-mt-3.5 max-md:-mb-2.5 max-md:justify-self-end max-md:py-3.25 max-md:font-semibold"
      >
        Forgot password?
      </Link>
      <Button type="submit" size="xl" className="mt-1 w-full max-md:mt-0" disabled={signIn.isPending}>
        {signIn.isPending ? "Signing in…" : "Sign in"}
        <ArrowRight className="size-4.5" strokeWidth={2.6} aria-hidden />
      </Button>
    </form>
  );
}
