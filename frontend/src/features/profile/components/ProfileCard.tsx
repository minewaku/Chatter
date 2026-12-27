import type { ReactNode } from "react";
import { tintFor } from "@/shared/lib/tint";
import { cn } from "@/shared/lib/utils";
import { ProfileAvatar } from "./UserAvatar";

/**
 * A user's profile as others see it: the banner with the avatar over its lower edge, then name and bio. The caller
 * gives it a frame and a width; `badge` sits next to the name, `children` (more facts, actions) go below the bio.
 */
export function ProfileCard({
  userId,
  name,
  bio,
  avatarUrl,
  bannerUrl,
  online = false,
  compact = false,
  badge,
  children,
}: {
  userId: string | undefined;
  name: string;
  bio?: string;
  avatarUrl?: string;
  bannerUrl?: string;
  online?: boolean;
  /** Smaller on a phone: a preview on a page, not a sheet of its own. */
  compact?: boolean;
  badge?: ReactNode;
  children?: ReactNode;
}) {
  return (
    <>
      <div
        className={cn("aspect-[5/2] bg-cover bg-center", tintFor(userId))}
        style={bannerUrl ? { backgroundImage: `url("${bannerUrl}")` } : undefined}
        data-testid="profile-banner"
      />
      <div className={cn("flex flex-col gap-3 px-4 pb-4", !compact && "max-md:gap-4 max-md:px-5 max-md:pb-7")}>
        <span className={cn("relative -mt-11 self-start", !compact && "max-md:-mt-12")}>
          <ProfileAvatar
            name={name}
            avatarUrl={avatarUrl}
            seed={userId}
            className={cn(
              "border-popover size-21 border-[5px] [&_[data-slot=avatar-fallback]]:text-[1.75rem]",
              compact
                ? "max-md:border-background max-md:size-18 max-md:border-4"
                : "max-md:size-23 max-md:[&_[data-slot=avatar-fallback]]:text-[2rem]",
            )}
          />
          {online && (
            <span
              className={cn(
                "bg-online border-popover absolute -right-0.5 -bottom-0.5 box-content size-4 rounded-full border-4",
                compact && "max-md:border-background max-md:size-3.5",
              )}
              aria-label="Online"
              role="img"
            />
          )}
        </span>
        <div className="flex flex-col gap-1.5">
          <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
            <strong
              className={cn(
                "font-display min-w-0 text-xl leading-[1.2] font-bold wrap-anywhere",
                !compact && "max-md:text-2xl",
              )}
            >
              {name}
            </strong>
            {badge}
          </div>
          {bio && <p className="text-label-foreground max-md:text-ui text-sm leading-snug wrap-anywhere">{bio}</p>}
        </div>
        {children}
      </div>
    </>
  );
}

/** The card's shape while the profile loads. */
export function ProfileCardSkeleton() {
  return (
    <div aria-busy="true">
      <div className="bg-muted aspect-[5/2] animate-pulse" />
      <div className="flex flex-col gap-3.5 px-4 pb-4 max-md:px-5 max-md:pb-10">
        <div className="bg-input border-popover rounded-squircle relative -mt-11 size-21 border-[5px]" />
        <div className="flex animate-pulse flex-col gap-3">
          <span className="bg-input h-4.5 w-37 rounded-sm" />
          <span className="bg-secondary h-[11px] rounded-sm" />
          <span className="bg-secondary h-[11px] w-[72%] rounded-sm" />
        </div>
      </div>
    </div>
  );
}
