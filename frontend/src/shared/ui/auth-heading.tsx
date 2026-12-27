import type { ReactNode } from "react";
import { Link } from "react-router";

/** The title block above a form on the auth pages. */
export function AuthHeading({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className="flex flex-col gap-2 max-md:gap-1.5">
      <h1 className="text-4xl font-bold tracking-tight max-md:text-3xl max-md:leading-[1.15]">{title}</h1>
      <p className="text-muted-foreground text-ui leading-normal break-words">{children}</p>
    </div>
  );
}

/** The "No account? Register" line under it. */
export function AuthFooter({ question, to, action }: { question: string; to: string; action: string }) {
  return (
    <p className="text-muted-foreground max-md:text-ui mt-2 text-sm max-md:mt-0">
      {question}{" "}
      <Link to={to} className="text-pink-soft font-bold hover:underline max-md:inline-block max-md:py-3.25">
        {action}
      </Link>
    </p>
  );
}
