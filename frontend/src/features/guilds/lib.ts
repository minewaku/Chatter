import type { Guild } from "./api";

const storage = import.meta.env.VITE_STORAGE_PUBLIC_URL?.replace(/\/+$/, "");

/** The guild icon's address, or undefined when it has none or the storage address is not configured. */
export function guildIconUrl(guild: Pick<Guild, "id" | "iconId">): string | undefined {
  if (!storage || !guild.id || !guild.iconId) return undefined;
  return `${storage}/guilds/${guild.id}/icon/${guild.iconId}`;
}

/** "Chatter Dev Team" → "CDT" (at most three letters), for guilds without an icon. */
export function guildInitials(name: string | undefined): string {
  const letters = (name ?? "")
    .split(/\s+/)
    .filter(Boolean)
    .map((word) => [...word][0])
    .join("");
  return (letters || "?").slice(0, 3).toUpperCase();
}

/** Accepts a bare invite code or a pasted invite link ending in /invite/<code>. */
export function inviteCodeFrom(input: string): string {
  const trimmed = input.trim();
  return /\/invite\/([^/?#\s]+)/.exec(trimmed)?.[1] ?? trimmed;
}

/** Messages for the `code`s these endpoints answer with (docs/api.md, "Errors"). */
export const guildErrorMessages: Record<string, string> = {
  forbidden: "You are not allowed to do that here.",
  not_found: "That does not exist (any more).",
  invite_unusable: "This invite has expired or has been used up.",
  owner_cannot_leave: "Transfer ownership or delete the guild before leaving it.",
  owner_protected: "The owner cannot be kicked or banned.",
  not_a_member: "That user is not a member of this guild.",
  image_rejected: "Use a JPEG, PNG or WebP image up to 10 MB and 1024×1024 pixels.",
  upload_expired: "The upload took too long. Try again.",
  upload_incomplete: "The upload has not finished yet. Try again.",
  too_many_attempts: "Too many requests. Wait a moment and try again.",
};

/** A readable message for a failed guild/channel call. */
export function guildErrorMessage(error: unknown): string {
  const code = (error as { code?: unknown } | null)?.code;
  return (typeof code === "string" && guildErrorMessages[code]) || "Something went wrong. Try again.";
}

/** A readable message for a failed join with an invite code. */
export function joinErrorMessage(error: unknown): string {
  const code = (error as { code?: unknown } | null)?.code;
  if (code === "not_found") return "No invite with that code.";
  if (code === "forbidden") return "You cannot join this guild.";
  return guildErrorMessage(error);
}
