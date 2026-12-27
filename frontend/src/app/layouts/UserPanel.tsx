import { useQueryClient } from "@tanstack/react-query";
import { LogOut, SlidersHorizontal } from "lucide-react";
import { useState } from "react";
import { signOut } from "@/features/auth";
import { ProfileAvatar, useMyProfile } from "@/features/profile";
import { useConnectionStatus } from "@/features/realtime";
import { useSession } from "@/shared/api/session";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { SettingsDialog } from "./SettingsDialog";

const statusText = { ready: "Online", connecting: "Connecting…", offline: "Offline" } as const;
const statusDot = { ready: "bg-online", connecting: "bg-warning", offline: "bg-faint-foreground" } as const;

/** The signed-in user (at the bottom of the sidebar, or in a corner of the home page; on a phone at its bottom) and the socket's state. */
export function UserPanel({ className }: { className?: string }) {
  const status = useConnectionStatus();
  const queryClient = useQueryClient();
  const userId = useSession((s) => s.userId);
  const profile = useMyProfile().data;
  const name = profile?.displayName || "You";
  const [settingsOpen, setSettingsOpen] = useState(false);

  const onSignOut = async () => {
    await signOut();
    queryClient.clear();
  };

  return (
    <div
      className={cn(
        "bg-popover flex items-center gap-2 py-2.5 pr-2.5 pl-3 max-md:gap-2.5 max-md:pt-2 max-md:pr-2 max-md:pb-4 max-md:pl-3.5",
        className,
      )}
    >
      <div className="relative">
        <ProfileAvatar
          name={name}
          avatarUrl={profile?.avatarUrl}
          seed={userId ?? undefined}
          className="size-9 max-md:size-9.5"
        />
        <span
          className={cn(
            "border-popover absolute -right-[3px] -bottom-[3px] box-content size-3 rounded-full border-[3px]",
            statusDot[status],
          )}
        />
      </div>
      <div className="min-w-0 flex-1">
        <div className="truncate text-sm font-semibold" data-testid="user-panel-name">
          {name}
        </div>
        <div className="text-muted-foreground truncate text-xs" data-testid="connection-status">
          {statusText[status]}
        </div>
      </div>
      <Button
        variant="ghost"
        size="icon-sm"
        className="size-8 rounded-sm max-md:size-11 max-md:rounded-xl"
        aria-label="Settings"
        onClick={() => setSettingsOpen(true)}
      >
        <SlidersHorizontal className="size-4.5 max-md:size-5" />
      </Button>
      <SettingsDialog open={settingsOpen} onOpenChange={setSettingsOpen} />
      <Button
        variant="ghost"
        size="icon-sm"
        className="size-8 rounded-sm max-md:size-11 max-md:rounded-xl"
        aria-label="Sign out"
        onClick={() => void onSignOut()}
      >
        <LogOut className="size-4.5 max-md:size-5" />
      </Button>
    </div>
  );
}
