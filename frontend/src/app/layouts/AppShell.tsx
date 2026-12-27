import { Outlet } from "react-router";
import { useGuildEvents } from "@/features/guilds";
import { useMessageEvents } from "@/features/messages";
import { useRealtimeConnection } from "@/features/realtime";
import { useIsPhone } from "@/shared/hooks/useIsPhone";
import { ServerRail } from "./ServerRail";

/**
 * The signed-in frame: the guild rail on the left, then the page. Each page renders its own sidebar, main column and
 * optional member list, because what they show depends on the route (home vs. a guild). On a phone the page has the whole
 * screen and a guild shows the rail in its drawer. The shell also holds the realtime socket and applies its events to
 * the caches.
 */
export function AppShell() {
  useRealtimeConnection();
  useGuildEvents();
  useMessageEvents();
  const phone = useIsPhone();
  return (
    <div className="bg-surface-rail flex h-full overflow-hidden max-md:h-dvh md:min-w-[64rem]">
      {!phone && <ServerRail />}
      <Outlet />
    </div>
  );
}
