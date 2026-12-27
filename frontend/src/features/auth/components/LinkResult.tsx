import { useQuery } from "@tanstack/react-query";
import { Check, CheckCheck, LoaderCircle, TimerOff, TriangleAlert, type LucideIcon } from "lucide-react";
import type { ReactNode } from "react";
import { Link, useSearchParams } from "react-router";
import { ApiRequestError } from "@/shared/api/errors";
import { paths } from "@/shared/paths";
import { AuthFooter, AuthHeading } from "@/shared/ui/auth-heading";
import { AuthSplit, type AuthPitch, type AuthTone } from "@/shared/ui/auth-split";
import { Button } from "@/shared/ui/button";
import { cn } from "@/shared/lib/utils";
import { confirmEmailChange, confirmVerification } from "../api";
import { ResendForm } from "./VerifyEmail";

/** What opening a mailed link came to. `error` is anything but a dead token: network, outage. */
type Outcome = "checking" | "done" | "already" | "invalid" | "error";

const look: Record<Outcome, { tone: AuthTone; icon: LucideIcon; tile: string }> = {
  checking: { tone: "violet", icon: LoaderCircle, tile: "bg-violet text-white [&_svg]:animate-spin" },
  done: { tone: "primary", icon: Check, tile: "bg-primary text-ink" },
  already: { tone: "info", icon: CheckCheck, tile: "bg-info text-ink" },
  invalid: { tone: "destructive", icon: TimerOff, tile: "bg-destructive text-ink" },
  error: { tone: "destructive", icon: TriangleAlert, tile: "bg-destructive text-ink" },
};

const checking: AuthPitch = { bubbles: ["hold on", "reading the link", "nearly there"], headline: ["One sec.", ""] };
const deadLink: AuthPitch = {
  bubbles: ["link expired", "or already used", "get a fresh one"],
  headline: ["Links don't", "last forever."],
};
const failed: AuthPitch = {
  bubbles: ["hmm", "that didn't work", "try once more"],
  headline: ["Something", "went sideways."],
};

type Copy = { pitch: AuthPitch; title: string; text: ReactNode };

/** Confirms `?token=` once with `confirm`, then shows the outcome on the split screen. */
function useLinkOutcome(kind: string, confirm: (token: string) => Promise<{ status?: string }>, already: string) {
  const token = useSearchParams()[0].get("token");
  const result = useQuery({
    queryKey: ["mailed-link", kind, token],
    queryFn: () => confirm(token!),
    enabled: Boolean(token),
    retry: false,
    staleTime: Infinity,
  });
  const outcome: Outcome = !token
    ? "invalid"
    : result.isPending
      ? "checking"
      : result.isSuccess
        ? result.data.status === already
          ? "already"
          : "done"
        : result.error instanceof ApiRequestError && result.error.code === "invalid_or_expired_token"
          ? "invalid"
          : "error";
  return { outcome, retry: () => void result.refetch() };
}

function LinkResult({ outcome, copy, children }: { outcome: Outcome; copy: Copy; children?: ReactNode }) {
  const { tone, icon: Icon, tile } = look[outcome];
  return (
    <AuthSplit tone={tone} pitch={copy.pitch}>
      <span
        className={cn(
          "flex size-16 -rotate-6 items-center justify-center rounded-[1.25rem] max-md:size-14 max-md:rounded-[1.125rem]",
          tile,
        )}
      >
        <Icon className="size-7.5" strokeWidth={2.2} aria-hidden />
      </span>
      <div role="status" aria-live="polite">
        <AuthHeading title={copy.title}>{copy.text}</AuthHeading>
      </div>
      {children}
    </AuthSplit>
  );
}

function PrimaryLink({ to, children }: { to: string; children: ReactNode }) {
  return (
    <Button asChild size="lg" className="mt-1.5 w-full max-md:h-12.5">
      <Link to={to}>{children}</Link>
    </Button>
  );
}

function RetryButton({ onClick }: { onClick: () => void }) {
  return (
    <Button type="button" variant="outline" size="lg" className="w-full font-bold max-md:h-12.5" onClick={onClick}>
      Try again
    </Button>
  );
}

const verifyCopy: Record<Outcome, Copy> = {
  checking: { pitch: checking, title: "Checking your link", text: "Hang tight while we confirm your email." },
  done: {
    pitch: { bubbles: ["email verified", "you're in", "say hi"], headline: ["You're in.", "Go say hi."] },
    title: "Email verified",
    text: "Your account is active. Sign in to start chatting.",
  },
  already: {
    pitch: { bubbles: ["been here before", "all set", "nothing to do"], headline: ["Already", "sorted."] },
    title: "Already verified",
    text: "This link was used before. Your account is active, so you can sign in.",
  },
  invalid: {
    pitch: deadLink,
    title: "This link no longer works",
    text: "Verification links work once and last 24 hours. Send yourself a new one.",
  },
  error: { pitch: failed, title: "Could not check the link", text: "Something went wrong on our side. Try again." },
};

/** `/verify-email/confirm?token=`: where the verification email's button lands. */
export function ConfirmVerification() {
  const { outcome, retry } = useLinkOutcome("verification", confirmVerification, "already_verified");
  return (
    <LinkResult outcome={outcome} copy={verifyCopy[outcome]}>
      {(outcome === "done" || outcome === "already") && <PrimaryLink to={paths.login}>Sign in</PrimaryLink>}
      {outcome === "invalid" && (
        <>
          <div className="bg-border h-px" />
          <ResendForm />
          <AuthFooter question="Already verified?" to={paths.login} action="Sign in" />
        </>
      )}
      {outcome === "error" && <RetryButton onClick={retry} />}
    </LinkResult>
  );
}

const changeCopy: Record<Outcome, Copy> = {
  checking: { pitch: checking, title: "Checking your link", text: "Hang tight while we confirm your new address." },
  done: {
    pitch: { bubbles: ["address updated", "same you", "new inbox"], headline: ["New address,", "same you."] },
    title: "Email changed",
    text: "Chatter now uses this address. Use it the next time you sign in.",
  },
  already: {
    pitch: { bubbles: ["been here before", "all set", "nothing to do"], headline: ["Already", "done."] },
    title: "Already confirmed",
    text: "This link was used before. Your account already uses this address.",
  },
  invalid: {
    pitch: deadLink,
    title: "This link no longer works",
    text: "Your email stays as it was. Ask for a new link from your account settings.",
  },
  error: { pitch: failed, title: "Could not check the link", text: "Something went wrong on our side. Try again." },
};

/** `/email-change/confirm?token=`: where the email-change mail's button lands. */
export function ConfirmEmailChange() {
  const { outcome, retry } = useLinkOutcome("email-change", confirmEmailChange, "already_confirmed");
  return (
    <LinkResult outcome={outcome} copy={changeCopy[outcome]}>
      {outcome === "error" ? (
        <RetryButton onClick={retry} />
      ) : (
        outcome !== "checking" && <PrimaryLink to={paths.home}>Open Chatter</PrimaryLink>
      )}
    </LinkResult>
  );
}
