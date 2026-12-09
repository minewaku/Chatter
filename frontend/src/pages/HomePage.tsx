import { MessagesSquare } from "lucide-react";
import { EmptyState, MainColumn, Sidebar } from "@/app/layouts/Columns";
import { UserPanel } from "@/app/layouts/UserPanel";

export function HomePage() {
  return (
    <>
      <Sidebar header="Home" footer={<UserPanel />}>
        <p className="text-muted-foreground px-2 py-1 text-xs">Your guilds appear in the rail on the left.</p>
      </Sidebar>
      <MainColumn header={<span className="font-semibold">Welcome</span>}>
        <EmptyState icon={<MessagesSquare className="size-10" aria-hidden />} title="Pick a guild to start chatting">
          Create a guild or join one with an invite: use the + button in the rail.
        </EmptyState>
      </MainColumn>
    </>
  );
}
