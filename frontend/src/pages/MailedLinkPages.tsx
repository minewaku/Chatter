import { ConfirmEmailChange, ConfirmVerification } from "@/features/auth";

export function VerifyEmailConfirmPage() {
  return <ConfirmVerification />;
}

export function EmailChangeConfirmPage() {
  return <ConfirmEmailChange />;
}
