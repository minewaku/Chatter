import { cn } from "@/shared/lib/utils";
import { Avatar, AvatarFallback, AvatarImage } from "@/shared/ui/avatar";
import { useProfile } from "../api";
import { displayNameOf } from "../lib";

/** An avatar from data already at hand; falls back to the first letter of the name. */
export function ProfileAvatar({
  name,
  avatarUrl,
  className,
}: {
  name: string;
  avatarUrl: string | undefined;
  className?: string;
}) {
  return (
    <Avatar className={cn("size-8", className)}>
      {avatarUrl && <AvatarImage src={avatarUrl} alt="" />}
      <AvatarFallback>{name.slice(0, 1).toUpperCase()}</AvatarFallback>
    </Avatar>
  );
}

/** Any user's avatar, loaded from their profile. */
export function UserAvatar({ userId, className }: { userId: string | undefined; className?: string }) {
  const profile = useProfile(userId).data;
  return <ProfileAvatar name={displayNameOf(profile, userId)} avatarUrl={profile?.avatarUrl} className={className} />;
}
