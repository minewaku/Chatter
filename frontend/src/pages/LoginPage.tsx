import { paths } from "@/shared/paths";
import { SignInForm } from "@/features/auth";
import { AuthFooter, AuthHeading } from "@/shared/ui/auth-heading";

export function LoginPage() {
  return (
    <>
      <AuthHeading title="Welcome back">Sign in to continue to Chatter.</AuthHeading>
      <SignInForm />
      <AuthFooter question="No account?" to={paths.register} action="Register" />
    </>
  );
}
