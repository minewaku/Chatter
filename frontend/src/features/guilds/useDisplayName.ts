import { useProfile } from "@/features/profile";

/** A member's display name from their profile; falls back to the user id while it loads or if it is missing. */
export function useDisplayName(userId: string | undefined): string {
  const profile = useProfile(userId).data;
  return profile?.displayName || (userId ? `User ${userId.slice(-4)}` : "Unknown");
}
