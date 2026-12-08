import { Hash, Users } from "lucide-react";
import { useParams } from "react-router";
import { EmptyState, MainColumn, RightColumn, Sidebar } from "@/app/layouts/Columns";
import { UserPanel } from "@/app/layouts/UserPanel";
import { Input } from "@/shared/ui/input";

/** A guild with one open channel: channels on the left, messages in the middle, members on the right. */
export function ChannelPage() {
  const { channelId } = useParams();
  return (
    <>
      <Sidebar header="Guild" footer={<UserPanel />}>
        <p className="text-muted-foreground px-2 py-1 text-xs">Channels load in Phase 3.</p>
      </Sidebar>
      <MainColumn
        header={
          <>
            <Hash className="text-muted-foreground size-5" aria-hidden />
            <span className="font-semibold">{channelId ?? "no channel"}</span>
          </>
        }
      >
        <EmptyState title="No messages yet">Messages load in Phase 4.</EmptyState>
        <div className="shrink-0 px-4 pb-6">
          <Input disabled placeholder="Message" className="bg-secondary h-11 border-0" />
        </div>
      </MainColumn>
      <RightColumn>
        <div className="text-muted-foreground flex items-center gap-2 text-xs font-semibold uppercase">
          <Users className="size-4" aria-hidden /> Members
        </div>
      </RightColumn>
    </>
  );
}
