import { Search } from "lucide-react";
import { type KeyboardEvent, memo, useMemo, useRef, useState } from "react";
import { useIsPhone } from "@/shared/hooks/useIsPhone";
import { Input } from "@/shared/ui/input";
import { type EmojiSection, emojiSections, searchEmoji } from "../emoji";

const Sections = memo(function Sections({
  sections,
  onPick,
}: {
  sections: EmojiSection[];
  onPick: (emoji: string) => void;
}) {
  return sections.map((section) => (
    <section key={section.id} aria-label={section.label}>
      <h3 className="bg-popover text-faint-foreground max-md:bg-card sticky top-0 z-10 px-1 py-1.5 font-sans text-xs font-semibold max-md:px-0 max-md:font-bold max-md:tracking-[0.08em] max-md:uppercase">
        {section.label}
      </h3>
      <div className="grid grid-cols-9 max-md:grid-cols-7 max-md:gap-0.5 max-md:pb-2.5">
        {section.emojis.map(({ native, name }) => (
          <button
            key={native}
            type="button"
            data-emoji
            tabIndex={-1} // reached with the arrow keys; tabbing through them all would trap the keyboard
            title={name}
            aria-label={name}
            onClick={() => onPick(native)}
            className="hover:bg-accent focus-visible:bg-accent focus-visible:ring-ring font-emoji flex size-9 items-center justify-center rounded-md text-xl outline-none focus-visible:ring-2 max-md:h-12 max-md:w-auto max-md:rounded-xl max-md:text-[1.6875rem]"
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
  const phone = useIsPhone();
  const columns = phone ? 7 : 9;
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
    const step = { ArrowDown: columns, ArrowUp: -columns, ArrowRight: 1, ArrowLeft: -1 }[e.key];
    if (!step || (inSearch && e.key !== "ArrowDown")) return;
    e.preventDefault();
    const buttons = [...(list.current?.querySelectorAll<HTMLButtonElement>("[data-emoji]") ?? [])];
    const index = inSearch ? 0 : buttons.indexOf(e.target as HTMLButtonElement) + step;
    if (index < 0) search.current?.focus();
    else buttons[Math.min(index, buttons.length - 1)]?.focus();
  };

  return (
    <div className="flex h-full flex-col" onKeyDown={onKeyDown}>
      <div className="relative p-2.5 pb-1.5 max-md:p-0 max-md:pb-2.5">
        <Search className="text-muted-foreground absolute top-3.75 left-3.5 size-5 md:hidden" aria-hidden />
        <Input
          ref={search}
          autoFocus={!phone}
          className="max-md:pl-11"
          aria-label="Search emoji"
          placeholder="Search emoji"
          value={query}
          onChange={(e) => {
            setQuery(e.target.value);
            list.current?.scrollTo({ top: 0 });
          }}
        />
      </div>
      <div ref={list} className="min-h-0 flex-1 overflow-y-auto px-2 pb-2 max-md:px-0 max-md:pb-5">
        {first ? (
          <Sections sections={sections} onPick={onPick} />
        ) : (
          <p className="text-muted-foreground px-1 py-6 text-center text-sm">No emoji found.</p>
        )}
      </div>
    </div>
  );
}
