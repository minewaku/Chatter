import { create } from "zustand";
import { useSession } from "@/shared/api/session";

export type ConnectionStatus = "offline" | "connecting" | "ready";

/** How long a typing indicator stays after its last `TYPING_START` (docs/api.md). */
export const TYPING_TTL = 8_000;

type RealtimeState = {
  status: ConnectionStatus;
  /** userId → online; anyone missing is offline. */
  online: Record<string, boolean>;
  /** channelId → userId → time (ms) the indicator expires; expired entries are removed. */
  typing: Record<string, Record<string, number>>;
  setStatus: (status: ConnectionStatus) => void;
  setOnline: (userIds: string[]) => void;
  reset: () => void;
  /** Applies the events this store follows; other features handle the rest. */
  apply: (type: string, data: unknown) => void;
};

function withoutTyping(typing: RealtimeState["typing"], channelId: string, userId: string) {
  const channel = typing[channelId];
  if (!channel?.[userId]) return typing;
  const rest = { ...channel };
  delete rest[userId];
  return { ...typing, [channelId]: rest };
}

export const useRealtime = create<RealtimeState>((set) => ({
  status: "offline",
  online: {},
  typing: {},
  setStatus: (status) => set({ status }),
  setOnline: (userIds) =>
    set((state) => ({ online: { ...state.online, ...Object.fromEntries(userIds.map((id) => [id, true])) } })),
  reset: () => set({ status: "offline", online: {}, typing: {} }),
  apply: (type, data) => {
    const d = (data ?? {}) as Record<string, unknown>;
    switch (type) {
      case "PRESENCE_UPDATE": {
        const userId = String(d.userId ?? "");
        if (userId) set((state) => ({ online: { ...state.online, [userId]: d.status === "online" } }));
        break;
      }
      case "TYPING_START": {
        const userId = String(d.userId ?? "");
        const channelId = String(d.channelId ?? "");
        if (!userId || !channelId || userId === useSession.getState().userId) break;
        const expires = Date.now() + TYPING_TTL;
        set((state) => ({
          typing: { ...state.typing, [channelId]: { ...state.typing[channelId], [userId]: expires } },
        }));
        // drop it unless another TYPING_START moved the expiry on
        setTimeout(() => {
          if (useRealtime.getState().typing[channelId]?.[userId] === expires)
            set((state) => ({ typing: withoutTyping(state.typing, channelId, userId) }));
        }, TYPING_TTL);
        break;
      }
      case "MESSAGE_CREATE": {
        // a sent message ends its author's typing indicator
        const channelId = String(d.channelId ?? "");
        const authorId = String(d.authorId ?? "");
        set((state) => ({ typing: withoutTyping(state.typing, channelId, authorId) }));
        break;
      }
    }
  },
}));
