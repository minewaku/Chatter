import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { profileApi } from "@/shared/api/client";
import { unwrap } from "@/shared/api/errors";
import type { components } from "@/shared/api/schema/profile";
import { useSession } from "@/shared/api/session";
import { uploadToTicket } from "@/shared/api/upload";

export type Profile = components["schemas"]["ProfileResponse"];

/** Query keys of this feature; realtime (Phase 4) patches the same keys. */
export const profileKeys = {
  me: ["profile", "@me"] as const,
  user: (userId: string) => ["profile", userId] as const,
};

/** The signed-in user's profile (display name, avatar). Phase 5 adds editing. */
export function useMyProfile() {
  return useQuery({
    queryKey: profileKeys.me,
    queryFn: async () => unwrap(await profileApi.GET("/api/v1/profiles/@me")),
  });
}

/** The most ids `GET /api/v1/profiles?ids=` takes in one request. */
const BATCH_LIMIT = 100;
/** How long ids are gathered before one batch read goes out: long enough for a render's worth of rows. */
const BATCH_WINDOW_MS = 10;
const USER_ID = /^[1-9][0-9]*$/;

type Waiter = { resolve: (profile: Profile) => void; reject: (error: unknown) => void };
let waiting = new Map<string, Waiter[]>();
let timer: ReturnType<typeof setTimeout> | undefined;

async function readBatch(ids: string[], waiters: Map<string, Waiter[]>) {
  try {
    const profiles = unwrap(await profileApi.GET("/api/v1/profiles", { params: { query: { ids } } }));
    const byId = new Map(profiles.map((profile) => [profile.userId, profile]));
    for (const id of ids) {
      const profile = byId.get(id);
      for (const waiter of waiters.get(id) ?? []) {
        if (profile) waiter.resolve(profile);
        else waiter.reject(new Error(`No profile returned for user ${id}`));
      }
    }
  } catch (error) {
    for (const id of ids) for (const waiter of waiters.get(id) ?? []) waiter.reject(error);
  }
}

function flush() {
  const batch = waiting;
  waiting = new Map();
  timer = undefined;
  const ids = [...batch.keys()];
  for (let start = 0; start < ids.length; start += BATCH_LIMIT) {
    void readBatch(ids.slice(start, start + BATCH_LIMIT), batch);
  }
}

/**
 * One user's profile, read together with every other id asked for in the same few milliseconds: a screen of member
 * rows or message authors becomes one `GET /api/v1/profiles?ids=…` (chunks of 100) instead of one request per user.
 */
function loadProfile(userId: string): Promise<Profile> {
  if (!USER_ID.test(userId)) return Promise.reject(new Error(`Not a user id: ${userId}`));
  return new Promise((resolve, reject) => {
    const list = waiting.get(userId);
    if (list) list.push({ resolve, reject });
    else waiting.set(userId, [{ resolve, reject }]);
    timer ??= setTimeout(flush, BATCH_WINDOW_MS);
  });
}

/**
 * Another user's profile, e.g. for a member list. Cached for 5 minutes. With `enabled: false` nothing is fetched,
 * but a profile already in the cache is still returned (lists use it to load only the rows that come into view).
 * With `fresh: true` a cached profile is shown at once and read again, so a new bio or banner is not missed.
 */
export function useProfile(
  userId: string | undefined,
  { enabled = true, fresh = false }: { enabled?: boolean; fresh?: boolean } = {},
) {
  return useQuery({
    queryKey: profileKeys.user(userId ?? ""),
    queryFn: () => loadProfile(userId!),
    enabled: !!userId && enabled,
    staleTime: 5 * 60_000,
    refetchOnMount: fresh ? "always" : true,
  });
}

export type ProfileImageSlot = "avatar" | "banner";
export type ProfileChanges = components["schemas"]["SaveProfileRequest"];

/** Writes a change to the caller's own profile into both cache entries it lives in: `@me` and their user id. */
function usePatchOwnProfile() {
  const queryClient = useQueryClient();
  const userId = useSession((s) => s.userId);
  return (patch: Partial<Profile>) => {
    const apply = (profile: Profile | undefined) => profile && { ...profile, ...patch };
    queryClient.setQueryData<Profile>(profileKeys.me, apply);
    if (userId) queryClient.setQueryData<Profile>(profileKeys.user(userId), apply);
  };
}

/** Saves the display name and bio; a field left out stays as it is. The service answers 204, so the cache is patched. */
export function useSaveProfile() {
  const patch = usePatchOwnProfile();
  return useMutation({
    mutationFn: async (changes: ProfileChanges) => {
      unwrap(await profileApi.PATCH("/api/v1/profiles/@me", { body: changes }));
      return changes;
    },
    onSuccess: (changes) => patch({ ...changes, updatedAt: new Date().toISOString() }),
  });
}

/** Ticket → upload to storage → commit (docs/api.md, "Uploads"); the slot then shows the new image. */
export function useSetProfileImage(slot: ProfileImageSlot) {
  const patch = usePatchOwnProfile();
  return useMutation({
    mutationFn: async (file: File) => {
      const ticket = unwrap(
        await profileApi.POST("/api/v1/profiles/@me/images/{slot}/upload", {
          params: { path: { slot } },
          body: { contentType: file.type, sizeBytes: file.size },
        }),
      );
      await uploadToTicket(ticket, file);
      return unwrap(
        await profileApi.POST("/api/v1/profiles/@me/images/commit", { body: { imageId: ticket.imageId ?? "" } }),
      );
    },
    onSuccess: (result) => patch(slot === "avatar" ? { avatarUrl: result.imageUrl } : { bannerUrl: result.imageUrl }),
  });
}

export function useRemoveProfileImage(slot: ProfileImageSlot) {
  const patch = usePatchOwnProfile();
  return useMutation({
    mutationFn: async () =>
      unwrap(await profileApi.DELETE("/api/v1/profiles/@me/images/{slot}", { params: { path: { slot } } })),
    onSuccess: () => patch(slot === "avatar" ? { avatarUrl: undefined } : { bannerUrl: undefined }),
  });
}
