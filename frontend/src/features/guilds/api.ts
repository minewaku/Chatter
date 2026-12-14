import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { messageApi } from "@/shared/api/client";
import { unwrap } from "@/shared/api/errors";
import { uploadToTicket } from "@/shared/api/upload";
import type { components } from "@/shared/api/schema/message";

type Schemas = components["schemas"];
export type Guild = Schemas["GuildResponse"];
export type Channel = Schemas["ChannelResponse"];
export type Member = Schemas["MemberResponse"];
export type Invite = Schemas["InviteResponse"];
export type Ban = Schemas["BanResponse"];

/** Query keys of this feature; realtime (Phase 4) patches the same keys. */
export const guildKeys = {
  all: ["guilds"] as const,
  detail: (guildId: string) => ["guilds", guildId] as const,
  members: (guildId: string) => ["guilds", guildId, "members"] as const,
  invites: (guildId: string) => ["guilds", guildId, "invites"] as const,
  bans: (guildId: string) => ["guilds", guildId, "bans"] as const,
};

const path = (guildId: string) => ({ params: { path: { guildId } } });

export function useGuilds() {
  return useQuery({
    queryKey: guildKeys.all,
    queryFn: async () => unwrap(await messageApi.GET("/api/v1/guilds")),
  });
}

/** One guild with its channels. */
export function useGuild(guildId: string | undefined) {
  return useQuery({
    queryKey: guildKeys.detail(guildId ?? ""),
    queryFn: async () => unwrap(await messageApi.GET("/api/v1/guilds/{guildId}", path(guildId!))),
    enabled: !!guildId,
  });
}

export function useMembers(guildId: string) {
  return useQuery({
    queryKey: guildKeys.members(guildId),
    // One page of up to 1000 (the maximum); paging with `after` is for when guilds get that big.
    queryFn: async () =>
      unwrap(
        await messageApi.GET("/api/v1/guilds/{guildId}/members", {
          params: { path: { guildId }, query: { limit: "1000" } },
        }),
      ),
  });
}

export function useInvites(guildId: string, enabled = true) {
  return useQuery({
    queryKey: guildKeys.invites(guildId),
    queryFn: async () => unwrap(await messageApi.GET("/api/v1/guilds/{guildId}/invites", path(guildId))),
    enabled,
  });
}

export function useBans(guildId: string, enabled = true) {
  return useQuery({
    queryKey: guildKeys.bans(guildId),
    queryFn: async () => unwrap(await messageApi.GET("/api/v1/guilds/{guildId}/bans", path(guildId))),
    enabled,
  });
}

/** Puts a guild (from create, join or update) into the list and its detail cache. */
export function useStoreGuild() {
  const queryClient = useQueryClient();
  return (guild: Guild) => {
    if (!guild.id) return;
    const previous = queryClient.getQueryData<Guild>(guildKeys.detail(guild.id));
    // GUILD_UPDATE-style answers may lack channels; keep the ones already known.
    const merged = { ...previous, ...guild, channels: guild.channels ?? previous?.channels };
    queryClient.setQueryData(guildKeys.detail(guild.id), merged);
    queryClient.setQueryData<Guild[]>(guildKeys.all, (list) =>
      list?.some((g) => g.id === guild.id)
        ? list.map((g) => (g.id === guild.id ? { ...g, ...guild } : g))
        : [...(list ?? []), merged],
    );
  };
}

/** Drops a guild the user no longer sees (deleted, left, kicked, banned). */
export function useForgetGuild() {
  const queryClient = useQueryClient();
  return (guildId: string) => {
    queryClient.setQueryData<Guild[]>(guildKeys.all, (list) => list?.filter((g) => g.id !== guildId));
    queryClient.removeQueries({ queryKey: guildKeys.detail(guildId) });
  };
}

export function useCreateGuild() {
  const store = useStoreGuild();
  return useMutation({
    mutationFn: async (body: Schemas["GuildRequest"]) => unwrap(await messageApi.POST("/api/v1/guilds", { body })),
    onSuccess: store,
  });
}

export function useJoinGuild() {
  const store = useStoreGuild();
  return useMutation({
    mutationFn: async (code: string) =>
      unwrap(await messageApi.POST("/api/v1/invites/{code}/join", { params: { path: { code } } })),
    onSuccess: store,
  });
}

export function useUpdateGuild(guildId: string) {
  const store = useStoreGuild();
  return useMutation({
    mutationFn: async (body: Schemas["GuildRequest"]) =>
      unwrap(await messageApi.PATCH("/api/v1/guilds/{guildId}", { ...path(guildId), body })),
    onSuccess: store,
  });
}

export function useDeleteGuild(guildId: string) {
  const forget = useForgetGuild();
  return useMutation({
    mutationFn: async () => unwrap(await messageApi.DELETE("/api/v1/guilds/{guildId}", path(guildId))),
    onSuccess: () => forget(guildId),
  });
}

export function useLeaveGuild(guildId: string) {
  const forget = useForgetGuild();
  return useMutation({
    mutationFn: async () => unwrap(await messageApi.DELETE("/api/v1/guilds/{guildId}/members/@me", path(guildId))),
    onSuccess: () => forget(guildId),
  });
}

export function useTransferOwnership(guildId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (userId: string) =>
      unwrap(await messageApi.PUT("/api/v1/guilds/{guildId}/owner", { ...path(guildId), body: { userId } })),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: guildKeys.detail(guildId) });
      void queryClient.invalidateQueries({ queryKey: guildKeys.all });
    },
  });
}

export function useKickMember(guildId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (userId: string) =>
      unwrap(
        await messageApi.DELETE("/api/v1/guilds/{guildId}/members/{userId}", {
          params: { path: { guildId, userId } },
        }),
      ),
    onSuccess: (_, userId) =>
      queryClient.setQueryData<Member[]>(guildKeys.members(guildId), (list) =>
        list?.filter((m) => m.userId !== userId),
      ),
  });
}

export function useBanMember(guildId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ userId, reason }: { userId: string; reason?: string }) =>
      unwrap(
        await messageApi.PUT("/api/v1/guilds/{guildId}/bans/{userId}", {
          params: { path: { guildId, userId } },
          body: { reason: reason || undefined },
        }),
      ),
    onSuccess: (_, { userId }) => {
      queryClient.setQueryData<Member[]>(guildKeys.members(guildId), (list) =>
        list?.filter((m) => m.userId !== userId),
      );
      void queryClient.invalidateQueries({ queryKey: guildKeys.bans(guildId) });
    },
  });
}

export function useUnban(guildId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (userId: string) =>
      unwrap(
        await messageApi.DELETE("/api/v1/guilds/{guildId}/bans/{userId}", { params: { path: { guildId, userId } } }),
      ),
    onSuccess: (_, userId) =>
      queryClient.setQueryData<Ban[]>(guildKeys.bans(guildId), (list) => list?.filter((b) => b.userId !== userId)),
  });
}

export function useCreateInvite(guildId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (body: Schemas["InviteRequest"]) =>
      unwrap(await messageApi.POST("/api/v1/guilds/{guildId}/invites", { ...path(guildId), body })),
    onSuccess: (invite) =>
      queryClient.setQueryData<Invite[]>(guildKeys.invites(guildId), (list) => (list ? [invite, ...list] : list)),
  });
}

export function useRevokeInvite(guildId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (code: string) =>
      unwrap(await messageApi.DELETE("/api/v1/invites/{code}", { params: { path: { code } } })),
    onSuccess: (_, code) =>
      queryClient.setQueryData<Invite[]>(guildKeys.invites(guildId), (list) => list?.filter((i) => i.code !== code)),
  });
}

/** Ticket → upload to storage → commit (docs/api.md, "Uploads"). */
export function useSetGuildIcon(guildId: string) {
  const store = useStoreGuild();
  return useMutation({
    mutationFn: async (file: File) => {
      const ticket = unwrap(
        await messageApi.POST("/api/v1/guilds/{guildId}/icon/upload", {
          ...path(guildId),
          body: { contentType: file.type, size: file.size },
        }),
      );
      await uploadToTicket(ticket, file);
      return unwrap(
        await messageApi.POST("/api/v1/guilds/{guildId}/icon/commit", {
          ...path(guildId),
          body: { imageId: ticket.imageId },
        }),
      );
    },
    onSuccess: store,
  });
}

export function useRemoveGuildIcon(guildId: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async () => unwrap(await messageApi.DELETE("/api/v1/guilds/{guildId}/icon", path(guildId))),
    onSuccess: () => {
      const clear = (g: Guild) => (g.id === guildId ? { ...g, iconId: undefined } : g);
      queryClient.setQueryData<Guild>(guildKeys.detail(guildId), (g) => g && clear(g));
      queryClient.setQueryData<Guild[]>(guildKeys.all, (list) => list?.map(clear));
    },
  });
}
