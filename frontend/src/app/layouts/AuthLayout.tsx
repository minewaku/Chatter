import { Outlet, useLocation } from "react-router";
import { paths } from "@/shared/paths";
import { Brand } from "@/shared/ui/brand";

type Pitch = { bubbles: [string, string, string]; headline: [string, string] };

const pitches: Record<string, Pitch> = {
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

const bubbleClass = "font-display absolute rounded-[1.375rem] px-5.5 py-4 text-[1.375rem] font-semibold";

/** Sign-in, registration and email verification: a lime brand panel next to the form. */
export function AuthLayout() {
  const { bubbles, headline } = pitches[useLocation().pathname] ?? pitches[paths.login]!;
  return (
    <div className="bg-ink flex min-h-full flex-wrap">
      <section className="bg-primary text-ink flex min-h-140 flex-[1_1_32.5rem] flex-col justify-between overflow-hidden px-14 py-12">
        <Brand inverted />
        <div className="relative h-75 max-w-130" aria-hidden>
          <div className={`${bubbleClass} bg-ink top-2.5 left-0 -rotate-4 rounded-bl-md text-white`}>{bubbles[0]}</div>
          <div className={`${bubbleClass} bg-destructive text-ink top-24 left-37.5 rotate-3 rounded-br-md`}>
            {bubbles[1]}
          </div>
          <div className={`${bubbleClass} bg-violet top-46.5 left-10 -rotate-2 rounded-bl-md text-white`}>
            {bubbles[2]}
          </div>
          <div className="bg-info absolute top-51.5 left-90 size-16 rotate-12 rounded-[1.25rem]" />
        </div>
        <h2 className="max-w-130 text-[3.5rem] leading-none font-bold tracking-tight">
          {headline[0]}
          <br />
          {headline[1]}
        </h2>
      </section>
      <section className="flex flex-[1_1_30rem] items-center justify-center px-6 py-12">
        <div className="flex w-full max-w-100 flex-col gap-5">
          <Outlet />
        </div>
      </section>
    </div>
  );
}
