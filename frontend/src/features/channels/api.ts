import { useMutation, useQueryClient } from "@tanstack/react-query";
import { type Channel, type Guild, guildKeys } from "@/features/guilds";
import { messageApi } from "@/shared/api/client";
import { unwrap } from "@/shared/api/errors";
import type { components } from "@/shared/api/schema/message";

type ChannelRequest = components["schemas"]["ChannelRequest"];

/** Channels live inside the guild detail (`GET /guilds/{id}`), so mutations patch that cache entry. */
function usePatchChannels(guildId: string) {
  const queryClient = useQueryClient();
  return (change: (channels: Channel[]) => Channel[]) =>
    queryClient.setQueryData<Guild>(guildKeys.detail(guildId), (guild) =>
      guild ? { ...guild, channels: change(guild.channels ?? []) } : guild,
    );
}

export function useCreateChannel(guildId: string) {
  const patch = usePatchChannels(guildId);
  return useMutation({
    mutationFn: async (body: ChannelRequest) =>
      unwrap(await messageApi.POST("/api/v1/guilds/{guildId}/channels", { params: { path: { guildId } }, body })),
    onSuccess: (channel) => patch((list) => (list.some((c) => c.id === channel.id) ? list : [...list, channel])),
  });
}

export function useUpdateChannel(guildId: string, channelId: string) {
  const patch = usePatchChannels(guildId);
  return useMutation({
    mutationFn: async (body: ChannelRequest) =>
      unwrap(await messageApi.PATCH("/api/v1/channels/{channelId}", { params: { path: { channelId } }, body })),
    onSuccess: (channel) => patch((list) => list.map((c) => (c.id === channel.id ? { ...c, ...channel } : c))),
  });
}

export function useDeleteChannel(guildId: string, channelId: string) {
  const patch = usePatchChannels(guildId);
  return useMutation({
    mutationFn: async () =>
      unwrap(await messageApi.DELETE("/api/v1/channels/{channelId}", { params: { path: { channelId } } })),
    onSuccess: () => patch((list) => list.filter((c) => c.id !== channelId)),
  });
}
