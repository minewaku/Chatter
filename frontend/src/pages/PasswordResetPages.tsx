import { ForgotPasswordForm, ResetPassword } from "@/features/auth";
import { paths } from "@/shared/paths";
import { AuthFooter, AuthHeading } from "@/shared/ui/auth-heading";

export function ForgotPasswordPage() {
  return (
    <>
      <AuthHeading title="Forgot your password?">We will mail you a link to choose a new one.</AuthHeading>
      <ForgotPasswordForm />
      <AuthFooter question="Remembered it?" to={paths.login} action="Sign in" />
    </>
  );
}

export function ResetPasswordPage() {
  return <ResetPassword />;
}
