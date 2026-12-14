import { useQueryClient } from "@tanstack/react-query";
import { useDispatch, useOnReady } from "@/features/realtime";
import { type Channel, type Guild, guildKeys, type Member, useForgetGuild, useStoreGuild } from "./api";

/** Keeps guilds, their channels and members in step with the socket. Mount once, in the app shell. */
export function useGuildEvents() {
  const queryClient = useQueryClient();
  const store = useStoreGuild();
  const forget = useForgetGuild();

  const patchChannels = (guildId: string, change: (channels: Channel[]) => Channel[]) =>
    queryClient.setQueryData<Guild>(guildKeys.detail(guildId), (guild) =>
      guild ? { ...guild, channels: change(guild.channels ?? []) } : guild,
    );
  const patchMembers = (guildId: string, change: (members: Member[]) => Member[]) =>
    queryClient.setQueryData<Member[]>(guildKeys.members(guildId), (list) => list && change(list));

  useDispatch((type, data) => {
    const d = data as Record<string, unknown>;
    const guildId = String(d.guildId ?? d.id ?? "");
    switch (type) {
      case "GUILD_CREATE":
        store(data as Guild);
        break;
      case "GUILD_UPDATE": {
        const guild = data as Guild;
        const before = queryClient.getQueryData<Guild>(guildKeys.detail(guildId));
        store(guild);
        // a new owner changes the members' owner flags
        if (before && guild.ownerId && before.ownerId !== guild.ownerId)
          void queryClient.invalidateQueries({ queryKey: guildKeys.members(guildId) });
        break;
      }
      case "GUILD_DELETE":
        forget(guildId);
        queryClient.removeQueries({ queryKey: guildKeys.detail(guildId) });
        break;
      case "GUILD_MEMBER_ADD": {
        const member = data as Member & { guildId: string };
        patchMembers(guildId, (list) =>
          list.some((m) => m.userId === member.userId)
            ? list
            : [...list, { userId: member.userId, joinedAt: member.joinedAt, owner: member.owner }],
        );
        break;
      }
      case "GUILD_MEMBER_REMOVE":
        patchMembers(guildId, (list) => list.filter((m) => m.userId !== d.userId));
        break;
      case "CHANNEL_CREATE":
      case "CHANNEL_UPDATE": {
        const channel = data as Channel;
        patchChannels(guildId, (list) =>
          list.some((c) => c.id === channel.id)
            ? list.map((c) => (c.id === channel.id ? { ...c, ...channel } : c))
            : [...list, channel],
        );
        break;
      }
      case "CHANNEL_DELETE":
        patchChannels(guildId, (list) => list.filter((c) => c.id !== d.channelId));
        break;
    }
  });

  // anything may have changed while disconnected
  useOnReady((resumed) => {
    if (resumed) void queryClient.invalidateQueries({ queryKey: guildKeys.all });
  });
}
