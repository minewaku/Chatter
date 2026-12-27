import type { ReactNode } from "react";
import { cn } from "@/shared/lib/utils";
import { Brand } from "./brand";

/** The brand panel's color. On a link result page it tells the outcome: done, already done, dead link, checking. */
export type AuthTone = "primary" | "info" | "destructive" | "violet";

export type AuthPitch = { bubbles: [string, string, string]; headline: [string, string] };

const tones: Record<AuthTone, { panel: string; mark: string; bubbles: [string, string, string] }> = {
  primary: {
    panel: "bg-primary text-ink",
    mark: "text-primary",
    bubbles: ["bg-destructive text-ink", "bg-violet text-white", "bg-info"],
  },
  info: {
    panel: "bg-info text-ink",
    mark: "text-info",
    bubbles: ["bg-primary text-ink", "bg-violet text-white", "bg-destructive"],
  },
  destructive: {
    panel: "bg-destructive text-ink",
    mark: "text-destructive",
    bubbles: ["bg-warning text-ink", "bg-violet text-white", "bg-primary"],
  },
  violet: {
    panel: "bg-violet text-white",
    mark: "text-violet",
    bubbles: ["bg-primary text-ink", "bg-info text-ink", "bg-destructive"],
  },
};

const bubbleClass =
  "font-display absolute rounded-[1.375rem] px-5.5 py-4 text-[1.375rem] font-semibold whitespace-nowrap max-md:rounded-[1.125rem] max-md:px-3.75 max-md:py-2.5 max-md:text-[1.0625rem]";

/**
 * The auth pages' split screen: a colored brand panel with chat bubbles next to a narrow column of content. On a phone
 * the panel is on top, and `compact` leaves only its logo, so the first fields of a long form stay above the keyboard.
 */
export function AuthSplit({
  tone = "primary",
  pitch,
  compact = false,
  children,
}: {
  tone?: AuthTone;
  pitch: AuthPitch;
  compact?: boolean;
  children: ReactNode;
}) {
  const { panel, mark, bubbles } = tones[tone];
  return (
    <div className="bg-ink flex min-h-full flex-wrap max-md:min-h-dvh max-md:flex-col max-md:flex-nowrap">
      <section
        className={cn(
          "flex min-h-140 flex-[1_1_32.5rem] flex-col justify-between overflow-hidden px-14 py-12",
          "max-md:relative max-md:min-h-0 max-md:flex-none max-md:px-6 max-md:pt-4.5",
          compact ? "max-md:pb-4.5" : "max-md:h-68 max-md:pb-6",
          panel,
        )}
      >
        <Brand
          inverted
          className="max-md:gap-2.5 max-md:text-xl"
          markClassName={cn(mark, "max-md:size-9 max-md:[&_svg]:size-5")}
        />
        <div
          className={cn(
            "relative h-75 max-w-130 max-md:absolute max-md:inset-0 max-md:h-auto max-md:max-w-none",
            compact && "max-md:hidden",
          )}
          aria-hidden
        >
          <div
            className={cn(
              bubbleClass,
              "bg-ink top-2.5 left-0 -rotate-4 rounded-bl-md text-white max-md:top-18 max-md:left-6 max-md:rounded-bl-[5px]",
            )}
          >
            {pitch.bubbles[0]}
          </div>
          <div
            className={cn(
              bubbleClass,
              "top-24 left-37.5 rotate-3 rounded-br-md max-md:top-28 max-md:left-34.5 max-md:rounded-br-[5px]",
              bubbles[0],
            )}
          >
            {pitch.bubbles[1]}
          </div>
          <div className={cn(bubbleClass, "top-46.5 left-10 -rotate-2 rounded-bl-md max-md:hidden", bubbles[1])}>
            {pitch.bubbles[2]}
          </div>
          <div
            className={cn(
              "absolute top-51.5 left-90 size-16 rotate-12 rounded-[1.25rem] max-md:top-14.5 max-md:right-6.5 max-md:left-auto max-md:size-10.5 max-md:rounded-xl",
              bubbles[2],
            )}
          />
        </div>
        <h2
          className={cn(
            "max-w-130 text-[3.5rem] leading-none font-bold tracking-tight max-md:relative max-md:text-[2.375rem] max-md:tracking-[-0.03em]",
            compact && "max-md:hidden",
          )}
        >
          {pitch.headline[0]}
          <br />
          {pitch.headline[1]}
        </h2>
      </section>
      <section className="flex flex-[1_1_30rem] items-center justify-center px-6 py-12 max-md:flex-1 max-md:items-start max-md:pt-7 max-md:pb-8">
        <div className="flex w-full max-w-100 flex-col gap-5 max-md:max-w-none max-md:gap-4.5">{children}</div>
      </section>
    </div>
  );
}
