import type { ReactNode } from "react";
import { Link, Outlet } from "react-router";
import { paths } from "@/shared/paths";
import { Brand } from "@/shared/ui/brand";

/** Full-screen pages outside the app shell (joining by invite, not found): centered on a dotted backdrop. */
export function BackdropLayout({ children }: { children?: ReactNode }) {
  return (
    <div className="bg-dots relative flex min-h-full items-center justify-center overflow-hidden px-5 py-12 max-md:min-h-dvh">
      <Link to={paths.home} className="absolute top-10 left-12 max-md:top-4.5 max-md:left-5">
        <Brand
          className="gap-2.5 text-[1.375rem] max-md:text-xl"
          markClassName="size-10 max-md:size-9 max-md:[&_svg]:size-5"
        />
      </Link>
      {children ?? <Outlet />}
    </div>
  );
}
