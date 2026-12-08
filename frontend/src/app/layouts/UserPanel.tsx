import { Settings } from "lucide-react";
import { Avatar, AvatarFallback } from "@/shared/ui/avatar";
import { Button } from "@/shared/ui/button";

/** The signed-in user at the bottom of the sidebar; Phase 2 fills in the real user. */
export function UserPanel() {
  return (
    <div className="flex items-center gap-2">
      <div className="relative">
        <Avatar className="size-8">
          <AvatarFallback>?</AvatarFallback>
        </Avatar>
        <span className="bg-online ring-surface-sidebar absolute -right-0.5 -bottom-0.5 size-3 rounded-full ring-2" />
      </div>
      <div className="min-w-0 flex-1 text-sm">
        <div className="truncate font-medium">Signed out</div>
        <div className="text-muted-foreground truncate text-xs">Phase 2</div>
      </div>
      <Button variant="ghost" size="icon" aria-label="Settings">
        <Settings className="size-4" />
      </Button>
    </div>
  );
}
