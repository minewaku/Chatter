import { tintFor } from "@/shared/lib/tint";
import { cn } from "@/shared/lib/utils";
import { Avatar, AvatarFallback, AvatarImage } from "@/shared/ui/avatar";
import { useProfile } from "../api";
import { displayNameOf } from "../lib";

/** An avatar from data already at hand; falls back to the first letter of the name. */
export function ProfileAvatar({
  name,
  avatarUrl,
  seed,
  className,
}: {
  name: string;
  avatarUrl: string | undefined;
  /** Picks the color behind the initial; the user id. */
  seed?: string;
  className?: string;
}) {
  return (
    <Avatar className={cn("rounded-squircle size-8.5", className)}>
      {avatarUrl && <AvatarImage src={avatarUrl} alt="" />}
      <AvatarFallback className={cn("rounded-squircle text-ui font-bold", tintFor(seed))}>
        {name.slice(0, 1).toUpperCase()}
      </AvatarFallback>
    </Avatar>
  );
}

/** Any user's avatar, loaded from their profile. */
export function UserAvatar({ userId, className }: { userId: string | undefined; className?: string }) {
  const profile = useProfile(userId).data;
  return (
    <ProfileAvatar
      name={displayNameOf(profile, userId)}
      avatarUrl={profile?.avatarUrl}
      seed={userId}
      className={className}
    />
  );
}
