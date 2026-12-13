import { Hash, ShieldAlert } from "lucide-react";
import { Link, Navigate, useParams } from "react-router";
import { EmptyState, MainColumn, RightColumn, Sidebar } from "@/app/layouts/Columns";
import { UserPanel } from "@/app/layouts/UserPanel";
import { paths } from "@/shared/paths";
import { ChannelList } from "@/features/channels";
import { GuildMenu, MemberList, useGuild } from "@/features/guilds";
import { Button } from "@/shared/ui/button";
import { Input } from "@/shared/ui/input";

/** A guild: channels on the left, the open channel in the middle (messages in Phase 4), members on the right. */
export function GuildPage() {
  const { guildId, channelId } = useParams();
  const guild = useGuild(guildId);

  if (guild.isError) {
    return (
      <MainColumn header={<span className="font-semibold">Guild</span>}>
        <EmptyState icon={<ShieldAlert className="size-10" aria-hidden />} title="This guild is not available">
          It may have been deleted, or you are no longer a member.
          <Button asChild variant="secondary" className="mt-3">
            <Link to={paths.home}>Back home</Link>
          </Button>
        </EmptyState>
      </MainColumn>
    );
  }

  const data = guild.data;
  const channels = data?.channels ?? [];
  const channel = channels.find((c) => c.id === channelId);
  // /channels/:guildId opens the first channel.
  if (data && !channelId && channels[0]?.id)
    return <Navigate to={paths.channel(data.id ?? "", channels[0].id)} replace />;

  return (
    <>
      <Sidebar header={data ? <GuildMenu guild={data} /> : "…"} footer={<UserPanel />}>
        {data && <ChannelList guild={data} />}
      </Sidebar>
      <MainColumn
        header={
          channel && (
            <>
              <Hash className="text-muted-foreground size-5 shrink-0" aria-hidden />
              <span className="font-semibold" data-testid="channel-title">
                {channel.name}
              </span>
              {channel.topic && (
                <span className="text-muted-foreground ml-2 truncate border-l pl-3 text-sm">{channel.topic}</span>
              )}
            </>
          )
        }
      >
        {!data ? (
          <EmptyState title="Loading…" />
        ) : channel ? (
          <>
            <EmptyState title={`Welcome to #${channel.name}`}>This is the start of the channel.</EmptyState>
            <div className="shrink-0 px-4 pb-6">
              <Input disabled placeholder={`Message #${channel.name}`} className="bg-secondary h-11 border-0" />
            </div>
          </>
        ) : channelId ? (
          <EmptyState title="Channel not found">It may have been deleted. Pick another channel on the left.</EmptyState>
        ) : (
          <EmptyState title="No channels yet">The owner can create one with the + next to “Channels”.</EmptyState>
        )}
      </MainColumn>
      <RightColumn>{data && <MemberList guild={data} />}</RightColumn>
    </>
  );
}
