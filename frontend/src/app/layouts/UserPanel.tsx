import { useQueryClient } from "@tanstack/react-query";
import { LogOut, Settings } from "lucide-react";
import { signOut } from "@/features/auth";
import { ProfileAvatar, useMyProfile } from "@/features/profile";
import { Button } from "@/shared/ui/button";

/** The signed-in user at the bottom of the sidebar. */
export function UserPanel() {
  const queryClient = useQueryClient();
  const profile = useMyProfile().data;
  const name = profile?.displayName || "You";

  const onSignOut = async () => {
    await signOut();
    queryClient.clear();
  };

  return (
    <div className="flex items-center gap-2">
      <div className="relative">
        <ProfileAvatar name={name} avatarUrl={profile?.avatarUrl} />
        <span className="bg-online ring-surface-sidebar absolute -right-0.5 -bottom-0.5 size-3 rounded-full ring-2" />
      </div>
      <div className="min-w-0 flex-1 text-sm">
        <div className="truncate font-medium" data-testid="user-panel-name">
          {name}
        </div>
        <div className="text-muted-foreground truncate text-xs">Online</div>
      </div>
      <Button variant="ghost" size="icon" aria-label="Settings">
        <Settings className="size-4" />
      </Button>
      <Button variant="ghost" size="icon" aria-label="Sign out" onClick={() => void onSignOut()}>
        <LogOut className="size-4" />
      </Button>
    </div>
  );
}
