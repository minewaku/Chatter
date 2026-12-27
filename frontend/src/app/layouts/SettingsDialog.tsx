import { SlidersHorizontal } from "lucide-react";
import { AccountSettings } from "@/features/auth";
import { ProfileSettings } from "@/features/profile";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/shared/ui/tabs";

/** The signed-in user's settings: how others see them (profile) and how they sign in (account). */
export function SettingsDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (open: boolean) => void }) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent phone="screen" className="content-start md:max-w-150">
        <DialogHeader icon={<SlidersHorizontal />} tone="violet">
          <DialogTitle>Settings</DialogTitle>
          <DialogDescription>Your profile and your account.</DialogDescription>
        </DialogHeader>
        <Tabs defaultValue="profile" className="gap-5.5">
          <TabsList>
            <TabsTrigger value="profile">Profile</TabsTrigger>
            <TabsTrigger value="account">Account</TabsTrigger>
          </TabsList>
          <TabsContent value="profile">
            <ProfileSettings />
          </TabsContent>
          <TabsContent value="account">
            <AccountSettings />
          </TabsContent>
        </Tabs>
      </DialogContent>
    </Dialog>
  );
}
