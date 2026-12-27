import { Crown, MoreHorizontal } from "lucide-react";
import { ProfileAvatar, displayNameOf, useProfile } from "@/features/profile";
import { useGuildPresence, useOnlineMap } from "@/features/realtime";
import { useSession } from "@/shared/api/session";
import { useIsPhone } from "@/shared/hooks/useIsPhone";
import { useSeen } from "@/shared/hooks/useSeen";
import { nameTintFor } from "@/shared/lib/tint";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/shared/ui/dropdown-menu";
import { type Guild, type Member, useMembers } from "../api";
import { type MemberAction, useGuildProfiles } from "../member-actions";
import { useIsGuildOwner } from "../useIsGuildOwner";
import { ProfilePopover } from "./ProfilePopover";

function MemberRow({
  member,
  online,
  canManage,
  onAction,
}: {
  member: Member;
  online: boolean;
  canManage: boolean;
  onAction: (action: MemberAction) => void;
}) {
  const userId = member.userId ?? "";
  // The profile is read only once the row nears the visible part of the list; rows seen together share one request.
  const [ref, seen] = useSeen<HTMLLIElement>();
  const profile = useProfile(userId, { enabled: seen });
  const name = displayNameOf(profile.data, userId);
  const phone = useIsPhone();
  const loading = !profile.data && !profile.isError;
  const act = (kind: MemberAction["kind"]) => () => onAction({ kind, userId, name });
  return (
    <li
      ref={ref}
      className="group hover:bg-muted has-[[data-slot=popover-trigger][data-state=open]]:bg-muted flex items-center rounded-md"
      data-testid="member-row"
    >
      <ProfilePopover userId={userId} name={name} side="left">
        <button
          type="button"
          className="focus-visible:ring-ring/60 flex min-w-0 flex-1 items-center gap-2.5 rounded-md px-2 py-1.5 text-left outline-none focus-visible:ring-[3px] max-md:h-12.5 max-md:gap-3 max-md:rounded-xl max-md:py-0"
        >
          <span className={cn("relative shrink-0", !online && (phone ? "opacity-60" : "opacity-45 grayscale"))}>
            <ProfileAvatar
              name={loading ? "" : name}
              avatarUrl={profile.data?.avatarUrl}
              seed={userId}
              className="max-md:size-9"
            />
            {(online || phone) && (
              <span
                className={cn(
                  "border-surface-sidebar absolute -right-[3px] -bottom-[3px] box-content size-2.5 rounded-full border-[3px]",
                  online ? "bg-online" : "bg-faint-foreground",
                )}
                aria-label={online ? "Online" : "Offline"}
                role="img"
              />
            )}
          </span>
          {loading ? (
            <span className="min-w-0 flex-1" aria-busy="true" aria-label="Loading member">
              <span className="bg-input block h-3 w-24 animate-pulse rounded-sm" />
            </span>
          ) : (
            <span
              className={cn(
                "text-ui min-w-0 flex-1 truncate font-semibold max-md:text-base",
                online || phone ? nameTintFor(userId) : "text-faint-foreground font-normal",
                phone && !online && "opacity-60",
              )}
            >
              {name}
            </span>
          )}
          {member.owner && <Crown className="text-owner size-4.5 fill-current" role="img" aria-label="Owner" />}
        </button>
      </ProfilePopover>
      {canManage && !member.owner && (
        <DropdownMenu>
          <DropdownMenuTrigger asChild>
            <Button
              variant="ghost"
              size="icon-xs"
              aria-label={`Manage ${name}`}
              className="bg-input text-foreground mr-2 opacity-0 group-hover:opacity-100 focus-visible:opacity-100 data-[state=open]:opacity-100 max-md:hidden"
            >
              <MoreHorizontal />
            </Button>
          </DropdownMenuTrigger>
          <DropdownMenuContent align="end">
            <DropdownMenuItem onSelect={act("transfer")}>Transfer ownership</DropdownMenuItem>
            <DropdownMenuSeparator />
            <DropdownMenuItem variant="destructive" onSelect={act("kick")}>
              Kick
            </DropdownMenuItem>
            <DropdownMenuItem variant="destructive" onSelect={act("ban")}>
              Ban
            </DropdownMenuItem>
          </DropdownMenuContent>
        </DropdownMenu>
      )}
    </li>
  );
}

/** The guild's members, owner first; the owner can kick, ban or hand over ownership from each row. */
export function MemberList({ guild }: { guild: Guild }) {
  const guildId = guild.id ?? "";
  const isOwner = useIsGuildOwner(guild);
  const members = useMembers(guildId);
  const { onAction } = useGuildProfiles();

  useGuildPresence(guildId);
  const onlineMap = useOnlineMap();
  const self = useSession((s) => s.userId);
  const isOnline = (m: Member) => !!m.userId && (onlineMap[m.userId] === true || m.userId === self);
  const list = members.data ?? [];
  const groups = [
    { label: "Owner", members: list.filter((m) => m.owner) },
    { label: "Online", members: list.filter((m) => !m.owner && isOnline(m)) },
    { label: "Offline", members: list.filter((m) => !m.owner && !isOnline(m)) },
  ].filter((group) => group.members.length > 0);

  if (members.isError) return <p className="text-muted-foreground px-2 text-sm">Could not load the members.</p>;
  return (
    <div className="flex flex-col gap-3.5" aria-label="Members" role="group">
      {groups.map((group) => (
        <section key={group.label} className="flex flex-col gap-1">
          <h3 className="text-faint-foreground px-2 pt-1 pb-1.5 font-sans text-[0.6875rem] font-bold tracking-[0.08em] uppercase max-md:text-xs">
            {group.label} — {group.members.length}
          </h3>
          <ul className="grid grid-cols-1 gap-1 max-md:gap-0" aria-label={group.label}>
            {group.members.map((member) => (
              <MemberRow
                key={member.userId}
                member={member}
                online={isOnline(member)}
                canManage={isOwner}
                onAction={onAction}
              />
            ))}
          </ul>
        </section>
      ))}
    </div>
  );
}
