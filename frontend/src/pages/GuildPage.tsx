import { Hash, Menu, ShieldAlert, Users, X } from "lucide-react";
import { useCallback, useState } from "react";
import { Link, Navigate, useParams } from "react-router";
import { EmptyState, MainColumn, RightColumn, Sidebar } from "@/app/layouts/Columns";
import { ServerRail } from "@/app/layouts/ServerRail";
import { SettingsDialog } from "@/app/layouts/SettingsDialog";
import { UserPanel } from "@/app/layouts/UserPanel";
import { paths } from "@/shared/paths";
import { ChannelList } from "@/features/channels";
import { GuildMenu, GuildProfilesProvider, InviteCard, MemberList, useGuild, useIsGuildOwner } from "@/features/guilds";
import { ChannelMessages } from "@/features/messages";
import { useIsPhone } from "@/shared/hooks/useIsPhone";
import { useSwipe } from "@/shared/hooks/useSwipe";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { Drawer } from "@/shared/ui/drawer";
import { Tooltip, TooltipContent, TooltipTrigger } from "@/shared/ui/tooltip";

const barButton = "size-11 shrink-0 rounded-xl";

/**
 * A guild: channels on the left, the open channel's messages in the middle, members on the right (can be hidden). On a
 * phone the messages fill the screen; the rail with the channels, and the members, are drawers opened by the buttons in
 * the header or a swipe.
 */
export function GuildPage() {
  const { guildId, channelId } = useParams();
  const guild = useGuild(guildId);
  const isOwner = useIsGuildOwner(guild.data);
  const [showMembers, setShowMembers] = useState(true);
  const [editingProfile, setEditingProfile] = useState(false);
  const phone = useIsPhone();
  const [drawer, setDrawer] = useState<"channels" | "members" | null>(null);
  const openChannels = () => setDrawer("channels");
  const openMembers = () => setDrawer("members");
  const closeDrawer = () => setDrawer(null);
  const swipe = useSwipe({ onRight: openChannels, onLeft: openMembers });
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
  // /channels/:guildId opens the first channel; the page stays, so an open drawer does not slide in again
  const first = data && !channelId ? channels[0]?.id : undefined;

  const membersLabel = showMembers ? "Hide member list" : "Show member list";

  const sidebar = (
    <Sidebar header={data ? <GuildMenu guild={data} /> : "…"} footer={<UserPanel />}>
      {data && (
        <>
          <InviteCard guild={data} />
          <ChannelList guild={data} onOpenChannel={closeDrawer} />
        </>
      )}
    </Sidebar>
  );
  const members = data && <MemberList guild={data} />;
  const main = (
    <MainColumn
      header={
        <>
          {phone && (
            <Button
              variant="ghost"
              size="icon"
              className={barButton}
              aria-label="Open guilds and channels"
              onClick={openChannels}
            >
              <Menu className="size-5.5" />
            </Button>
          )}
          {channel && phone && (
            <div className="flex min-w-0 flex-1 flex-col gap-px">
              <span className="flex items-center gap-1.5 leading-[1.2]">
                <Hash className="text-primary size-4.5 shrink-0" strokeWidth={2.4} aria-hidden />
                <span className="truncate" data-testid="channel-title">
                  {channel.name}
                </span>
              </span>
              {channel.topic && (
                <span className="text-muted-foreground truncate font-sans text-xs font-normal">{channel.topic}</span>
              )}
            </div>
          )}
          {channel && !phone && (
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
          {!(phone && channel) && <span className="flex-1" />}
          {data && phone && (
            <Button
              variant="ghost"
              size="icon"
              className={barButton}
              aria-label="Show member list"
              onClick={openMembers}
            >
              <Users className="size-5.5" />
            </Button>
          )}
          {data && !phone && (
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
      {!data || first ? (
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
        <EmptyState title="Channel not found">
          It may have been deleted. Pick another channel{phone ? " from the menu" : " on the left"}.
        </EmptyState>
      ) : (
        <EmptyState title="No channels yet">The owner can create one with the + next to “Channels”.</EmptyState>
      )}
    </MainColumn>
  );

  return (
    <GuildProfilesProvider guild={data} onEditProfile={editProfile}>
      {first && <Navigate to={paths.channel(data?.id ?? "", first)} replace />}
      {phone ? (
        <>
          <div className="flex min-w-0 flex-1" {...swipe}>
            {main}
          </div>
          <Drawer
            side="left"
            title="Guilds and channels"
            open={drawer === "channels"}
            onOpenChange={(open) => !open && closeDrawer()}
            className="w-83.5"
          >
            <ServerRail />
            {sidebar}
          </Drawer>
          <Drawer
            side="right"
            title="Members"
            open={drawer === "members"}
            onOpenChange={(open) => !open && closeDrawer()}
            className="bg-surface-sidebar w-75 flex-col"
          >
            <div className="h-header font-display border-secondary flex shrink-0 items-center border-b pr-1.5 pl-5 text-[1.0625rem] font-bold">
              <span className="flex-1" aria-hidden>
                Members
              </span>
              <Button variant="ghost" size="icon" className={barButton} aria-label="Close" onClick={closeDrawer}>
                <X className="size-5" />
              </Button>
            </div>
            <div className="min-h-0 flex-1 overflow-y-auto px-3 py-3.5">{members}</div>
          </Drawer>
        </>
      ) : (
        <>
          {sidebar}
          {main}
          {showMembers && <RightColumn>{members}</RightColumn>}
        </>
      )}
      <SettingsDialog open={editingProfile} onOpenChange={setEditingProfile} />
    </GuildProfilesProvider>
  );
}
