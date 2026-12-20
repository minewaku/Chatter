import { Hash, ShieldAlert, Users } from "lucide-react";
import { useCallback, useState } from "react";
import { Link, Navigate, useParams } from "react-router";
import { EmptyState, MainColumn, RightColumn, Sidebar } from "@/app/layouts/Columns";
import { SettingsDialog } from "@/app/layouts/SettingsDialog";
import { UserPanel } from "@/app/layouts/UserPanel";
import { paths } from "@/shared/paths";
import { ChannelList } from "@/features/channels";
import { GuildMenu, GuildProfilesProvider, InviteCard, MemberList, useGuild, useIsGuildOwner } from "@/features/guilds";
import { ChannelMessages } from "@/features/messages";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";

/** A guild: channels on the left, the open channel's messages in the middle, members on the right (can be hidden). */
export function GuildPage() {
  const { guildId, channelId } = useParams();
  const guild = useGuild(guildId);
  const isOwner = useIsGuildOwner(guild.data);
  const [showMembers, setShowMembers] = useState(true);
  const [editingProfile, setEditingProfile] = useState(false);
  const editProfile = useCallback(() => setEditingProfile(true), []);

  if (guild.isError) {
    return (
      <MainColumn header="Guild">
        <EmptyState
          art={
            <span className="bg-destructive text-ink flex size-18 -rotate-6 items-center justify-center rounded-3xl">
              <ShieldAlert className="size-9" />
            </span>
          }
          title="This guild is not available"
        >
          It may have been deleted, or you are no longer a member.
          <Button asChild variant="outline" size="lg">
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

  const membersLabel = showMembers ? "Hide member list" : "Show member list";

  return (
    <GuildProfilesProvider guild={data} onEditProfile={editProfile}>
      <Sidebar header={data ? <GuildMenu guild={data} /> : "…"} footer={<UserPanel />}>
        {data && (
          <>
            <InviteCard guild={data} />
            <ChannelList guild={data} />
          </>
        )}
      </Sidebar>
      <MainColumn
        header={
          <>
            {channel && (
              <>
                <Hash className="text-primary size-5.5 shrink-0" strokeWidth={2.4} aria-hidden />
                <span className="truncate" data-testid="channel-title">
                  {channel.name}
                </span>
                {channel.topic && (
                  <>
                    <span className="bg-input h-5.5 w-px shrink-0" aria-hidden />
                    <span className="text-muted-foreground min-w-0 truncate font-sans text-sm font-normal">
                      {channel.topic}
                    </span>
                  </>
                )}
              </>
            )}
            <span className="flex-1" />
            {data && (
              <Tooltip>
                <TooltipTrigger asChild>
                  <Button
                    variant="ghost"
                    size="icon"
                    aria-label={membersLabel}
                    aria-pressed={showMembers}
                    onClick={() => setShowMembers((v) => !v)}
                    className={cn("rounded-md", showMembers && "bg-secondary text-primary hover:text-primary")}
                  >
                    <Users className="size-5" />
                  </Button>
                </TooltipTrigger>
                <TooltipContent>{membersLabel}</TooltipContent>
              </Tooltip>
            )}
          </>
        }
      >
        {!data ? (
          <EmptyState title="Loading…" />
        ) : channel?.id ? (
          <ChannelMessages
            key={channel.id}
            channelId={channel.id}
            channelName={channel.name ?? ""}
            ownerId={data.ownerId}
            viewerIsOwner={isOwner}
          />
        ) : channelId ? (
          <EmptyState title="Channel not found">It may have been deleted. Pick another channel on the left.</EmptyState>
        ) : (
          <EmptyState title="No channels yet">The owner can create one with the + next to “Channels”.</EmptyState>
        )}
      </MainColumn>
      {showMembers && <RightColumn>{data && <MemberList guild={data} />}</RightColumn>}
      <SettingsDialog open={editingProfile} onOpenChange={setEditingProfile} />
    </GuildProfilesProvider>
  );
}
