import { Ban, CircleAlert, Crown, Pencil, UserX } from "lucide-react";
import { type ReactNode, useState } from "react";
import { displayNameOf, ProfileCard, ProfileCardSkeleton, useProfile } from "@/features/profile";
import { useGuildPresence, useIsOnline } from "@/features/realtime";
import { useSession } from "@/shared/api/session";
import { useIsPhone } from "@/shared/hooks/useIsPhone";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { Dialog, DialogContent, DialogTitle, DialogTrigger } from "@/shared/ui/dialog";
import { Popover, PopoverContent, PopoverTrigger } from "@/shared/ui/popover";
import { useMembers } from "../api";
import { type MemberAction, useGuildProfiles } from "../member-actions";
import { OwnerBadge } from "./OwnerBadge";

const phoneButton = "max-md:h-12 max-md:rounded-xl max-md:text-base max-md:font-bold";
const dangerButton = cn(
  "border-destructive-border bg-destructive-surface text-pink-soft hover:bg-destructive-border flex-1 font-bold",
  phoneButton,
);

function LoadError({ onRetry }: { onRetry: () => void }) {
  return (
    <div className="flex flex-col gap-4 p-5 max-md:pt-10 max-md:pb-7">
      <div role="alert" className="flex items-center gap-3.5">
        <span className="bg-destructive text-ink flex size-11 shrink-0 -rotate-6 items-center justify-center rounded-xl">
          <CircleAlert className="size-5.5" strokeWidth={2.4} aria-hidden />
        </span>
        <span className="leading-snug font-semibold">Could not load this profile.</span>
      </div>
      <Button variant="outline" className={phoneButton} onClick={onRetry}>
        Try again
      </Button>
    </div>
  );
}

/** The popover's content, mounted only while it is open. Someone who left the guild has no date and no actions. */
function GuildProfile({ userId, onClose }: { userId: string; onClose: () => void }) {
  const { guildId, ownerId, onAction, onEditProfile } = useGuildProfiles();
  const self = useSession((s) => s.userId);
  const profile = useProfile(userId, { fresh: true });
  const members = useMembers(guildId);
  const member = members.data?.find((m) => m.userId === userId);
  const left = !!members.data && !member;
  // the member list loads this too, but it may be hidden
  useGuildPresence(guildId);
  const isMe = userId === self;
  const online = useIsOnline(userId) || isMe;

  if (!profile.data)
    return profile.isError ? <LoadError onRetry={() => void profile.refetch()} /> : <ProfileCardSkeleton />;

  const name = displayNameOf(profile.data, userId);
  const act = (kind: MemberAction["kind"]) => () => {
    onClose();
    onAction({ kind, userId, name });
  };
  const edit = () => {
    onClose();
    onEditProfile();
  };
  return (
    <ProfileCard
      userId={userId}
      name={name}
      bio={profile.data.bio}
      avatarUrl={profile.data.avatarUrl}
      bannerUrl={profile.data.bannerUrl}
      online={online && !left}
      badge={userId === ownerId && <OwnerBadge />}
    >
      {member?.joinedAt && (
        <div className="flex items-baseline justify-between border-t pt-3 text-[0.8125rem] max-md:pt-3.5 max-md:text-sm">
          <span className="text-muted-foreground">Member since</span>
          <time className="font-semibold" dateTime={member.joinedAt}>
            {new Date(member.joinedAt).toLocaleDateString([], { month: "short", day: "numeric", year: "numeric" })}
          </time>
        </div>
      )}
      {isMe ? (
        // the margin leaves room for the button's solid drop
        <Button className={cn("mb-[5px]", phoneButton)} onClick={edit}>
          <Pencil /> Edit profile
        </Button>
      ) : (
        member &&
        !!self &&
        self === ownerId && (
          <div className="flex flex-col gap-2 max-md:gap-2.5">
            <Button variant="outline" className={phoneButton} onClick={act("transfer")}>
              <Crown /> Transfer ownership
            </Button>
            <div className="flex gap-2 max-md:gap-2.5">
              <Button variant="outline" className={dangerButton} onClick={act("kick")}>
                <UserX /> Kick
              </Button>
              <Button variant="outline" className={dangerButton} onClick={act("ban")}>
                <Ban /> Ban
              </Button>
            </div>
          </div>
        )
      )}
    </ProfileCard>
  );
}

/**
 * Opens a user's profile beside `children`, the button that was clicked; on a phone in a sheet. Needs a `GuildProfilesProvider` around it.
 */
export function ProfilePopover({
  userId,
  name,
  side,
  children,
}: {
  userId: string | undefined;
  /** Names the popover for screen readers. */
  name: string;
  side: "left" | "right";
  children: ReactNode;
}) {
  const [open, setOpen] = useState(false);
  const phone = useIsPhone();
  if (!userId) return children;
  if (phone)
    return (
      <Dialog open={open} onOpenChange={setOpen}>
        <DialogTrigger asChild>{children}</DialogTrigger>
        <DialogContent
          showCloseButton={false}
          aria-describedby={undefined}
          // the handle lies on the banner
          handleClassName="bg-white/70"
          className="bg-popover block max-md:p-0"
          data-testid="profile-popover"
        >
          <DialogTitle className="sr-only">{name}</DialogTitle>
          <GuildProfile userId={userId} onClose={() => setOpen(false)} />
        </DialogContent>
      </Dialog>
    );
  return (
    <Popover open={open} onOpenChange={setOpen}>
      <PopoverTrigger asChild>{children}</PopoverTrigger>
      <PopoverContent
        side={side}
        align="start"
        sideOffset={side === "right" ? 12 : 16}
        collisionPadding={16}
        hideWhenDetached
        aria-label={name}
        className="rounded-shell w-80 overflow-hidden"
        data-testid="profile-popover"
      >
        <GuildProfile userId={userId} onClose={() => setOpen(false)} />
      </PopoverContent>
    </Popover>
  );
}
