import { Outlet } from "react-router";
import { ServerRail } from "./ServerRail";

/**
 * The signed-in frame: the guild rail on the left, then the page. Each page renders its own sidebar, main column and
 * optional member list, because what they show depends on the route (home vs. a guild).
 */
export function AppShell() {
  return (
    <div className="flex h-full min-w-[64rem] overflow-hidden">
      <ServerRail />
      <Outlet />
    </div>
  );
}
