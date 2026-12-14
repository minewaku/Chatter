/** Each accent as a fill (avatar, guild initials) and as text on dark (the user's name next to it). */
const TINTS = [
  { fill: "bg-violet text-white", text: "text-violet-soft" },
  { fill: "bg-warning text-ink", text: "text-warning-soft" },
  { fill: "bg-info text-ink", text: "text-info" },
  { fill: "bg-destructive text-ink", text: "text-pink-soft" },
];
const USER_TINTS = [...TINTS, { fill: "bg-primary text-ink", text: "text-primary" }];

function pick(seed: string | undefined, kind: "user" | "guild") {
  const tints = kind === "user" ? USER_TINTS : TINTS;
  let hash = 0;
  for (const char of seed ?? "") hash = (hash * 31 + char.charCodeAt(0)) >>> 0;
  return tints[hash % tints.length]!;
}

/**
 * A stable accent for a user or guild that has no picture, so the same one keeps the same color everywhere. Guilds never
 * get lime: in the rail it means "selected".
 */
export function tintFor(seed: string | undefined, kind: "user" | "guild" = "user"): string {
  return pick(seed, kind).fill;
}

/** The text color of a user's name, matching the color behind their initial. */
export function nameTintFor(seed: string | undefined): string {
  return pick(seed, "user").text;
}
