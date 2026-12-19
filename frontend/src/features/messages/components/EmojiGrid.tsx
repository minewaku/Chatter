import { type KeyboardEvent, memo, useMemo, useRef, useState } from "react";
import { Input } from "@/shared/ui/input";
import { type EmojiSection, emojiSections, searchEmoji } from "../emoji";

const COLUMNS = 9;

const Sections = memo(function Sections({
  sections,
  onPick,
}: {
  sections: EmojiSection[];
  onPick: (emoji: string) => void;
}) {
  return sections.map((section) => (
    <section key={section.id} aria-label={section.label}>
      <h3 className="bg-popover text-faint-foreground sticky top-0 z-10 px-1 py-1.5 font-sans text-xs font-semibold">
        {section.label}
      </h3>
      <div className="grid grid-cols-9">
        {section.emojis.map(({ native, name }) => (
          <button
            key={native}
            type="button"
            data-emoji
            tabIndex={-1} // reached with the arrow keys; tabbing through them all would trap the keyboard
            title={name}
            aria-label={name}
            onClick={() => onPick(native)}
            className="hover:bg-accent focus-visible:bg-accent focus-visible:ring-ring font-emoji flex size-9 items-center justify-center rounded-md text-xl outline-none focus-visible:ring-2"
          >
            {native}
          </button>
        ))}
      </div>
    </section>
  ));
});

/** Search and every emoji by category. Arrow keys move through the grid; Enter in the search takes the first match. */
export default function EmojiGrid({ onPick }: { onPick: (emoji: string) => void }) {
  const [query, setQuery] = useState("");
  const search = useRef<HTMLInputElement>(null);
  const list = useRef<HTMLDivElement>(null);
  const searching = query.trim() !== "";
  const sections = useMemo(
    () => (searching ? [{ id: "results", label: "Results", emojis: searchEmoji(query) }] : emojiSections),
    [searching, query],
  );
  const first = sections[0]?.emojis[0];

  const onKeyDown = (e: KeyboardEvent) => {
    const inSearch = e.target === search.current;
    if (inSearch && e.key === "Enter" && !e.nativeEvent.isComposing) {
      e.preventDefault();
      if (searching && first) onPick(first.native);
      return;
    }
    const step = { ArrowDown: COLUMNS, ArrowUp: -COLUMNS, ArrowRight: 1, ArrowLeft: -1 }[e.key];
    if (!step || (inSearch && e.key !== "ArrowDown")) return;
    e.preventDefault();
    const buttons = [...(list.current?.querySelectorAll<HTMLButtonElement>("[data-emoji]") ?? [])];
    const index = inSearch ? 0 : buttons.indexOf(e.target as HTMLButtonElement) + step;
    if (index < 0) search.current?.focus();
    else buttons[Math.min(index, buttons.length - 1)]?.focus();
  };

  return (
    <div className="flex h-full flex-col" onKeyDown={onKeyDown}>
      <div className="p-2.5 pb-1.5">
        <Input
          ref={search}
          autoFocus
          aria-label="Search emoji"
          placeholder="Search emoji"
          value={query}
          onChange={(e) => {
            setQuery(e.target.value);
            list.current?.scrollTo({ top: 0 });
          }}
        />
      </div>
      <div ref={list} className="min-h-0 flex-1 overflow-y-auto px-2 pb-2">
        {first ? (
          <Sections sections={sections} onPick={onPick} />
        ) : (
          <p className="text-muted-foreground px-1 py-6 text-center text-sm">No emoji found.</p>
        )}
      </div>
    </div>
  );
}
