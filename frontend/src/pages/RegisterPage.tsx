import { paths } from "@/shared/paths";
import { RegisterForm } from "@/features/auth";
import { AuthFooter, AuthHeading } from "@/shared/ui/auth-heading";

export function RegisterPage() {
  return (
    <>
      <AuthHeading title="Create an account">We will send a link to verify your email.</AuthHeading>
      <RegisterForm />
      <AuthFooter question="Already registered?" to={paths.login} action="Sign in" />
    </>
  );
}
