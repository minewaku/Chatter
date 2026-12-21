import { create } from "zustand";

type HistoryState = {
  /** Channels that got new messages while older history was shown, by channel id. */
  missed: Record<string, true>;
  /** The message being fetched to jump to, by channel id. */
  jumping: Record<string, string>;
  setMissed: (channelId: string, missed: boolean) => void;
  setJumping: (channelId: string, messageId: string | undefined) => void;
};

function toggle<T>(map: Record<string, T>, key: string, value: T | undefined): Record<string, T> {
  if (value === undefined) {
    if (!(key in map)) return map;
    const rest = { ...map };
    delete rest[key];
    return rest;
  }
  return map[key] === value ? map : { ...map, [key]: value };
}

/** Client state of browsing older history; the history itself is in the query cache. */
export const useHistoryState = create<HistoryState>((set) => ({
  missed: {},
  jumping: {},
  setMissed: (channelId, missed) => set((s) => ({ missed: toggle(s.missed, channelId, missed ? true : undefined) })),
  setJumping: (channelId, messageId) => set((s) => ({ jumping: toggle(s.jumping, channelId, messageId) })),
}));
