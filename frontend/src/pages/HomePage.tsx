import { UserPanel } from "@/app/layouts/UserPanel";
import { CreateGuildCard, GuildCard, JoinInviteCard, useGuilds } from "@/features/guilds";
import { useMyProfile } from "@/features/profile";

/** Home: a greeting, create or join a guild, and a card for each guild the user is in. */
export function HomePage() {
  const name = useMyProfile().data?.displayName;
  const guilds = useGuilds();
  const list = guilds.data ?? [];
  const summary =
    list.length === 0
      ? "Create a guild or join one with an invite to start chatting."
      : `You're in ${list.length} ${list.length === 1 ? "guild" : "guilds"}. Pick one to jump back in.`;

  return (
    <main className="bg-surface-sidebar rounded-tl-shell mt-2 flex min-w-0 flex-1 flex-col gap-8 overflow-y-auto px-12 py-10">
      <div className="flex items-start justify-between gap-6">
        <div className="flex flex-col gap-1.5">
          <h1 className="text-[2.5rem] leading-tight font-bold tracking-[-0.03em]">
            {name ? `Hey ${name}.` : "Hey there."}
          </h1>
          <p className="text-muted-foreground">{guilds.isPending ? " " : summary}</p>
        </div>
        <UserPanel className="w-64 shrink-0 rounded-xl" />
      </div>
      <div className="grid grid-cols-[repeat(auto-fit,minmax(20rem,1fr))] gap-4">
        <CreateGuildCard />
        <JoinInviteCard />
      </div>
      {list.length > 0 && (
        <section className="flex flex-col gap-3.5">
          <h2 className="text-faint-foreground font-sans text-xs font-bold tracking-[0.08em] uppercase">Your guilds</h2>
          <div className="grid grid-cols-[repeat(auto-fill,minmax(15rem,1fr))] gap-4">
            {list.map((guild) => (
              <GuildCard key={guild.id} guild={guild} />
            ))}
          </div>
        </section>
      )}
      {guilds.isError && <p className="text-pink-soft text-sm">Could not load your guilds.</p>}
    </main>
  );
}
