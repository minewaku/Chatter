import type { Profile } from "./api";

/** The name to show for a user: the profile's display name, else a short form of the user id. */
export function displayNameOf(profile: Profile | undefined, userId: string | undefined): string {
  return profile?.displayName || (userId ? `User ${userId.slice(-4)}` : "Unknown");
}

/** Messages for the `code`s the profile endpoints answer with (services/profile README, "Errors"). */
const profileErrorMessages: Record<string, string> = {
  validation_failed: "Check the highlighted fields.",
  image_rejected: "That image was refused. Check its type, size and dimensions.",
  upload_expired: "The upload took too long. Try again.",
  upload_incomplete: "The upload has not finished yet. Try again.",
  not_found: "The upload could not be found. Try again.",
  service_unavailable: "Storage is unavailable right now. Try again later.",
  too_many_attempts: "Too many requests. Wait a moment and try again.",
};

export function profileErrorMessage(error: unknown): string {
  const code = (error as { code?: unknown } | null)?.code;
  return (typeof code === "string" && profileErrorMessages[code]) || "Something went wrong. Try again.";
}

/** Characters as a person sees them: a family emoji or an accented letter counts once, as the service counts them. */
export function visibleLength(text: string): number {
  return [...new Intl.Segmenter(undefined, { granularity: "grapheme" }).segment(text)].length;
}
