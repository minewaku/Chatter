import type { EmojiMartData } from "@emoji-mart/data";
// Set 15 on purpose: the message service checks emoji with Java 21, which knows Unicode 15. Only the lazy EmojiGrid may
// import this module, so the data stays out of the main bundle.
import raw from "@emoji-mart/data/sets/15/native.json";

export type EmojiEntry = { native: string; name: string };
export type EmojiSection = { id: string; label: string; emojis: EmojiEntry[] };

const data = raw as unknown as EmojiMartData;

const LABELS: Record<string, string> = {
  people: "Smileys & people",
  nature: "Animals & nature",
  foods: "Food & drink",
  activity: "Activities",
  places: "Travel & places",
  objects: "Objects",
  symbols: "Symbols",
  flags: "Flags",
};

const COMMON = ["+1", "heart", "joy", "tada", "open_mouth", "cry", "fire", "eyes", "pray"];

function entries(ids: string[]): EmojiEntry[] {
  return ids.flatMap((id) => {
    const emoji = data.emojis[id];
    const native = emoji?.skins[0]?.native;
    return native ? [{ native, name: emoji.name }] : [];
  });
}

export const emojiSections: EmojiSection[] = [
  { id: "common", label: "Common", emojis: entries(COMMON) },
  ...data.categories.map(({ id, emojis }) => ({ id, label: LABELS[id] ?? id, emojis: entries(emojis) })),
];

const searchable = data.categories.flatMap(({ emojis }) =>
  emojis.flatMap((id) => {
    const [entry] = entries([id]);
    const emoji = data.emojis[id];
    if (!entry || !emoji) return [];
    return [{ entry, name: emoji.name.toLowerCase(), words: [id, ...emoji.keywords].join(" ").toLowerCase() }];
  }),
);

/** Emoji whose name or keywords contain every word of the query; names that start with it come first. */
export function searchEmoji(query: string): EmojiEntry[] {
  const text = query.trim().toLowerCase();
  const terms = text.split(/\s+/);
  const found = searchable.filter(({ name, words }) => terms.every((t) => name.includes(t) || words.includes(t)));
  const rank = (name: string) => (name.startsWith(text) ? 0 : name.includes(text) ? 1 : 2);
  return found.sort((a, b) => rank(a.name) - rank(b.name)).map(({ entry }) => entry);
}
