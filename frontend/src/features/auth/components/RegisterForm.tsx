import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import { useForm } from "react-hook-form";
import { useNavigate } from "react-router";
import { paths } from "@/shared/paths";
import { ApiRequestError, applyFieldErrors } from "@/shared/api/errors";
import { Button } from "@/shared/ui/button";
import { register } from "../api";
import { registerSchema, type RegisterValues } from "../schemas";
import { FormAlert } from "@/shared/ui/form-field";
import { AuthField } from "./AuthField";

const FIELDS = ["email", "username", "birthday", "password"] as const;

const messages: Record<string, string> = {
  account_already_exists: "An account with this email or username already exists.",
  verification_pending: "This email is registered but not verified yet. Check your inbox or send a new link.",
};

export type RegisteredState = { email: string; verificationMailSent: boolean };

export function RegisterForm() {
  const navigate = useNavigate();
  const form = useForm<RegisterValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: { email: "", username: "", birthday: "", password: "" },
  });
  const { errors } = form.formState;

  const submit = useMutation({
    mutationFn: register,
    onSuccess: (result, values) => {
      const state: RegisteredState = {
        email: values.email,
        verificationMailSent: result.verificationMailSent ?? false,
      };
      navigate(paths.verifyEmail, { state });
    },
    onError: (error, values) => {
      if (!(error instanceof ApiRequestError)) return;
      if (error.code === "verification_pending") {
        navigate(paths.verifyEmail, { state: { email: values.email, verificationMailSent: false } });
        return;
      }
      applyFieldErrors(error, FIELDS, form.setError);
    },
  });

  const error = submit.error;
  const formError =
    error instanceof ApiRequestError
      ? (messages[error.code] ?? (error.fieldErrors.length ? undefined : "Something went wrong. Try again."))
      : error
        ? "Something went wrong. Try again."
        : undefined;

  return (
    <form className="grid gap-4.5" noValidate onSubmit={form.handleSubmit((values) => submit.mutate(values))}>
      <FormAlert message={formError} />
      <AuthField
        id="register-email"
        label="Email"
        type="email"
        autoComplete="email"
        error={errors.email?.message}
        {...form.register("email")}
      />
      <AuthField
        id="register-username"
        label="Username"
        autoComplete="username"
        error={errors.username?.message}
        {...form.register("username")}
      />
      <AuthField
        id="register-birthday"
        label="Birthday"
        type="date"
        autoComplete="bday"
        error={errors.birthday?.message}
        {...form.register("birthday")}
      />
      <AuthField
        id="register-password"
        label="Password"
        type="password"
        autoComplete="new-password"
        error={errors.password?.message}
        {...form.register("password")}
      />
      <Button type="submit" size="xl" className="mt-1 w-full max-md:mt-0" disabled={submit.isPending}>
        {submit.isPending ? "Creating account…" : "Register"}
      </Button>
    </form>
  );
}
