import { Link } from "react-router";
import { BackdropLayout } from "@/app/layouts/BackdropLayout";
import { Button } from "@/shared/ui/button";

const digitClass =
  "font-display text-ink flex h-37.5 w-30 items-center justify-center rounded-[2.25rem] text-8xl font-bold max-md:h-29 max-md:w-23 max-md:rounded-[1.75rem] max-md:text-7xl";

export function NotFoundPage() {
  return (
    <BackdropLayout>
      <section className="flex flex-col items-center gap-5.5 text-center">
        <div className="flex items-end gap-3.5 max-md:gap-2" aria-hidden>
          <span className={`${digitClass} bg-destructive -rotate-8`}>4</span>
          <span className={`${digitClass} bg-primary -translate-y-4.5 max-md:-translate-y-3.5`}>0</span>
          <span className={`${digitClass} bg-info rotate-8`}>4</span>
        </div>
        <h1 className="mt-3 text-[2.5rem] font-bold tracking-tight max-md:text-[2rem]">Page not found</h1>
        <Button
          asChild
          variant="outline"
          size="lg"
          className="border-outline-strong bg-background h-13 px-5.5 font-bold max-md:h-12.5 max-md:px-4 max-md:text-base"
        >
          <Link to="/">Back to Chatter</Link>
        </Button>
      </section>
    </BackdropLayout>
  );
}
