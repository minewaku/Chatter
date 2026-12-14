import { Outlet } from "react-router";
import { useGuildEvents } from "@/features/guilds";
import { useMessageEvents } from "@/features/messages";
import { useRealtimeConnection } from "@/features/realtime";
import { ServerRail } from "./ServerRail";

/**
 * The signed-in frame: the guild rail on the left, then the page. Each page renders its own sidebar, main column and
 * optional member list, because what they show depends on the route (home vs. a guild). The shell also holds the
 * realtime socket and applies its events to the caches.
 */
export function AppShell() {
  useRealtimeConnection();
  useGuildEvents();
  useMessageEvents();
  return (
    <div className="bg-surface-rail flex h-full min-w-[64rem] overflow-hidden">
      <ServerRail />
      <Outlet />
    </div>
  );
}
