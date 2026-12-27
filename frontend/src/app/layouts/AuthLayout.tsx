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
  [paths.forgotPassword]: {
    bubbles: ["locked out?", "happens to us all", "we got you"],
    headline: ["Back in", "a minute."],
  },
  [paths.resetPassword]: {
    bubbles: ["new password", "make it a good one", "welcome back"],
    headline: ["Fresh key,", "same door."],
  },
};

/** The pages whose form needs the height of a phone screen. */
const compactPages: string[] = [paths.register, paths.verifyEmail];

/** Sign-in, registration, email verification and password reset: a lime brand panel next to the form. */
export function AuthLayout() {
  const { pathname } = useLocation();
  return (
    <AuthSplit pitch={pitches[pathname] ?? pitches[paths.login]!} compact={compactPages.includes(pathname)}>
      <Outlet />
    </AuthSplit>
  );
}
