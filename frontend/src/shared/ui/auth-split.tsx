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

const bubbleClass = "font-display absolute rounded-[1.375rem] px-5.5 py-4 text-[1.375rem] font-semibold";

/** The auth pages' split screen: a colored brand panel with chat bubbles next to a narrow column of content. */
export function AuthSplit({
  tone = "primary",
  pitch,
  children,
}: {
  tone?: AuthTone;
  pitch: AuthPitch;
  children: ReactNode;
}) {
  const { panel, mark, bubbles } = tones[tone];
  return (
    <div className="bg-ink flex min-h-full flex-wrap">
      <section
        className={cn("flex min-h-140 flex-[1_1_32.5rem] flex-col justify-between overflow-hidden px-14 py-12", panel)}
      >
        <Brand inverted markClassName={mark} />
        <div className="relative h-75 max-w-130" aria-hidden>
          <div className={`${bubbleClass} bg-ink top-2.5 left-0 -rotate-4 rounded-bl-md text-white`}>
            {pitch.bubbles[0]}
          </div>
          <div className={cn(bubbleClass, "top-24 left-37.5 rotate-3 rounded-br-md", bubbles[0])}>
            {pitch.bubbles[1]}
          </div>
          <div className={cn(bubbleClass, "top-46.5 left-10 -rotate-2 rounded-bl-md", bubbles[1])}>
            {pitch.bubbles[2]}
          </div>
          <div className={cn("absolute top-51.5 left-90 size-16 rotate-12 rounded-[1.25rem]", bubbles[2])} />
        </div>
        <h2 className="max-w-130 text-[3.5rem] leading-none font-bold tracking-tight">
          {pitch.headline[0]}
          <br />
          {pitch.headline[1]}
        </h2>
      </section>
      <section className="flex flex-[1_1_30rem] items-center justify-center px-6 py-12">
        <div className="flex w-full max-w-100 flex-col gap-5">{children}</div>
      </section>
    </div>
  );
}
