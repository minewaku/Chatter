import { Outlet, useLocation } from "react-router";
import { paths } from "@/shared/paths";
import { AuthSplit, type AuthPitch } from "@/shared/ui/auth-split";

const pitches: Record<string, AuthPitch> = {
  [paths.login]: {
    bubbles: ["you around?", "signing in now", "see you in #general"],
    headline: ["Your people.", "Always on."],
  },
  [paths.register]: {
    bubbles: ["new here?", "grab a username", "we saved you a seat"],
    headline: ["Find your", "people."],
  },
  [paths.verifyEmail]: {
    bubbles: ["check your inbox", "link sent", "almost there"],
    headline: ["One click", "and you're in."],
  },
};

/** Sign-in, registration and email verification: a lime brand panel next to the form. */
export function AuthLayout() {
  return (
    <AuthSplit pitch={pitches[useLocation().pathname] ?? pitches[paths.login]!}>
      <Outlet />
    </AuthSplit>
  );
}
