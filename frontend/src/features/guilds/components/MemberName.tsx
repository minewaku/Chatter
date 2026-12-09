import { useProfile } from "@/features/profile";
import { Avatar, AvatarFallback, AvatarImage } from "@/shared/ui/avatar";
import { cn } from "@/shared/lib/utils";
import { useDisplayName } from "../useDisplayName";

export function MemberAvatar({ userId, className }: { userId: string | undefined; className?: string }) {
  const profile = useProfile(userId).data;
  const name = useDisplayName(userId);
  return (
    <Avatar className={cn("size-8", className)}>
      {profile?.avatarUrl && <AvatarImage src={profile.avatarUrl} alt="" />}
      <AvatarFallback>{name.slice(0, 1).toUpperCase()}</AvatarFallback>
    </Avatar>
  );
}

export function MemberName({ userId }: { userId: string | undefined }) {
  return <>{useDisplayName(userId)}</>;
}
