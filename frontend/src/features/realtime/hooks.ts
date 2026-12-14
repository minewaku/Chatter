import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useMemo, useRef } from "react";
import { messageApi } from "@/shared/api/client";
import { unwrap } from "@/shared/api/errors";
import { useSession } from "@/shared/api/session";
import { type DispatchHandler, gateway, type ReadyHandler } from "./socket";
import { useRealtime } from "./store";

const presenceKeys = {
  all: ["presence"] as const,
  guild: (guildId: string) => ["presence", guildId] as const,
};

/** Keeps the socket open while the user is signed in. Mount once, in the app shell. */
export function useRealtimeConnection() {
  const signedIn = useSession((s) => s.status === "signed-in");
  const queryClient = useQueryClient();
  useEffect(() => {
    if (!signedIn) return;
    gateway.start();
    // after a reconnect the online list may be stale: ask again
    const off = gateway.onReady((resumed) => {
      if (!resumed) return;
      useRealtime.setState({ online: {} });
      void queryClient.invalidateQueries({ queryKey: presenceKeys.all });
    });
    return () => {
      off();
      gateway.stop();
    };
  }, [signedIn, queryClient]);
}

/** Subscribes to every DISPATCH event; the handler may change between renders. */
export function useDispatch(handler: DispatchHandler) {
  const ref = useRef(handler);
  useEffect(() => {
    ref.current = handler;
  });
  useEffect(() => gateway.onDispatch((type, data) => ref.current(type, data)), []);
}

/** Runs after each READY (`resumed` is true after a reconnect). */
export function useOnReady(handler: ReadyHandler) {
  const ref = useRef(handler);
  useEffect(() => {
    ref.current = handler;
  });
  useEffect(() => gateway.onReady((resumed) => ref.current(resumed)), []);
}

export function useConnectionStatus() {
  return useRealtime((s) => s.status);
}

/** Loads who is online in a guild; later changes come from `PRESENCE_UPDATE`. */
export function useGuildPresence(guildId: string | undefined) {
  return useQuery({
    queryKey: presenceKeys.guild(guildId ?? ""),
    queryFn: async () => {
      const list = unwrap(
        await messageApi.GET("/api/v1/guilds/{guildId}/presences", { params: { path: { guildId: guildId! } } }),
      );
      useRealtime.getState().setOnline(list.filter((p) => p.status === "online").flatMap((p) => p.userId ?? []));
      return list;
    },
    enabled: !!guildId,
    staleTime: Infinity,
  });
}

/** Whether a user is online; the signed-in user is online while the socket is ready. */
export function useIsOnline(userId: string | undefined) {
  const self = useSession((s) => s.userId);
  return useRealtime((s) => !!userId && (s.online[userId] === true || (userId === self && s.status === "ready")));
}

/** A selector-friendly view of the online map, for lists that group by presence. */
export function useOnlineMap() {
  return useRealtime((s) => s.online);
}

/** The users typing in a channel right now (never the signed-in user). */
export function useTypingUsers(channelId: string): string[] {
  const entries = useRealtime((s) => s.typing[channelId]);
  return useMemo(() => Object.keys(entries ?? {}), [entries]);
}

const TYPING_INTERVAL = 5_000;

/** Returns `typing()` to call on every keystroke (announces at most every 5 s) and `sent()` to call after a send. */
export function useTypingAnnouncer(channelId: string) {
  const last = useRef(0);
  return useMemo(
    () => ({
      typing() {
        const now = Date.now();
        if (now - last.current < TYPING_INTERVAL) return;
        last.current = now;
        void messageApi.POST("/api/v1/channels/{channelId}/typing", { params: { path: { channelId } } });
      },
      sent() {
        last.current = 0;
      },
    }),
    [channelId],
  );
}
