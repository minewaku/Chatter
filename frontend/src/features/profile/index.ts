import { useQuery } from "@tanstack/react-query";
import { profileApi } from "@/shared/api/client";
import { unwrap } from "@/shared/api/errors";

/** The signed-in user's profile (display name, avatar). Phase 5 adds editing. */
export function useMyProfile() {
  return useQuery({
    queryKey: ["profile", "@me"],
    queryFn: async () => unwrap(await profileApi.GET("/api/v1/profiles/@me")),
  });
}

/** Another user's profile, e.g. for a member list. Cached for 5 minutes. */
export function useProfile(userId: string | undefined) {
  return useQuery({
    queryKey: ["profile", userId],
    queryFn: async () =>
      unwrap(await profileApi.GET("/api/v1/profiles/{userId}", { params: { path: { userId: userId! } } })),
    enabled: !!userId,
    staleTime: 5 * 60_000,
  });
}
