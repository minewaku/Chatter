import { UserPanel } from "@/app/layouts/UserPanel";
import { CreateGuildCard, GuildCard, JoinInviteCard, useGuilds } from "@/features/guilds";
import { useMyProfile } from "@/features/profile";
import { useIsPhone } from "@/shared/hooks/useIsPhone";
import { Brand } from "@/shared/ui/brand";

/**
 * Home: a greeting, create or join a guild, and a card for each guild the user is in. A phone has no rail here, so the
 * guilds come first and the user panel is a bar at the bottom.
 */
export function HomePage() {
  const name = useMyProfile().data?.displayName;
  const guilds = useGuilds();
  const phone = useIsPhone();
  const list = guilds.data ?? [];
  const summary =
    list.length === 0
      ? "Create a guild or join one with an invite to start chatting."
      : `You're in ${list.length} ${list.length === 1 ? "guild" : "guilds"}. Pick one to jump back in.`;

  return (
    <main className="bg-surface-sidebar md:rounded-tl-shell flex min-w-0 flex-1 flex-col max-md:min-h-0 md:mt-2 md:overflow-y-auto">
      {phone && (
        <header className="h-header flex shrink-0 items-center px-4">
          <Brand className="gap-2.5 text-[1.1875rem]" markClassName="size-8.5 [&_svg]:size-5" />
        </header>
      )}
      <div className="flex flex-col gap-8 px-12 py-10 max-md:min-h-0 max-md:flex-1 max-md:gap-5 max-md:overflow-y-auto max-md:px-4 max-md:pt-3.5 max-md:pb-5">
        <div className="flex items-start justify-between gap-6">
          <div className="flex min-w-0 flex-col gap-1.5 max-md:gap-1">
            <h1 className="text-[2.5rem] font-bold tracking-[-0.03em] break-words max-md:text-[2.125rem] max-md:leading-[1.1]">
              {name ? `Hey ${name}.` : "Hey there."}
            </h1>
            <p className="text-muted-foreground max-md:leading-snug">{guilds.isPending ? " " : summary}</p>
          </div>
          {!phone && <UserPanel className="w-64 shrink-0 rounded-xl" />}
        </div>
        <div className="grid grid-cols-[repeat(auto-fit,minmax(20rem,1fr))] gap-4 max-md:order-1 max-md:grid-cols-1 max-md:gap-3">
          <CreateGuildCard />
          <JoinInviteCard />
        </div>
        {list.length > 0 && (
          <section className="flex flex-col gap-3.5 max-md:gap-2.5">
            <h2 className="text-faint-foreground font-sans text-xs font-bold tracking-[0.08em] uppercase">
              Your guilds
            </h2>
            <div className="grid grid-cols-[repeat(auto-fit,minmax(15rem,1fr))] gap-4 max-md:grid-cols-1 max-md:gap-2.5">
              {list.map((guild) => (
                <GuildCard key={guild.id} guild={guild} />
              ))}
            </div>
          </section>
        )}
        {guilds.isError && <p className="text-pink-soft text-sm">Could not load your guilds.</p>}
      </div>
      {phone && <UserPanel className="shrink-0" />}
    </main>
  );
}
