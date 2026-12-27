import { zodResolver } from "@hookform/resolvers/zod";
import { Plus } from "lucide-react";
import { useForm } from "react-hook-form";
import { z } from "zod";
import { ApiRequestError, applyFieldErrors } from "@/shared/api/errors";
import { isPhone } from "@/shared/hooks/useIsPhone";
import { Button, phoneButtonClass } from "@/shared/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { FormAlert, FormField } from "@/shared/ui/form-field";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/shared/ui/tabs";
import { useCreateGuild, useJoinGuild } from "../api";
import { guildErrorMessage, inviteCodeFrom, joinErrorMessage } from "../lib";
import { useOpenGuild } from "../useOpenGuild";

const createSchema = z.object({
  name: z.string().trim().min(1, "Give the guild a name.").max(100, "At most 100 characters."),
});
const joinSchema = z.object({ invite: z.string().trim().min(1, "Paste an invite code or link.") });

function CreateGuildForm({ onDone }: { onDone: () => void }) {
  const form = useForm({ resolver: zodResolver(createSchema), defaultValues: { name: "" } });
  const open = useOpenGuild(onDone);
  const create = useCreateGuild();
  const submit = form.handleSubmit(({ name }) =>
    create.mutate(
      { name },
      {
        onSuccess: open,
        onError: (error) => error instanceof ApiRequestError && applyFieldErrors(error, ["name"], form.setError),
      },
    ),
  );
  return (
    <form className="grid gap-4.5" noValidate onSubmit={submit}>
      <FormAlert message={create.isError ? guildErrorMessage(create.error) : undefined} />
      <FormField
        id="guild-name"
        label="Guild name"
        autoFocus={!isPhone()}
        autoComplete="off"
        error={form.formState.errors.name?.message}
        {...form.register("name")}
      />
      <Button type="submit" size="lg" className={phoneButtonClass} disabled={create.isPending}>
        {create.isPending ? "Creating…" : "Create guild"}
      </Button>
    </form>
  );
}

function JoinGuildForm({ onDone }: { onDone: () => void }) {
  const form = useForm({ resolver: zodResolver(joinSchema), defaultValues: { invite: "" } });
  const open = useOpenGuild(onDone);
  const join = useJoinGuild();
  const submit = form.handleSubmit(({ invite }) => join.mutate(inviteCodeFrom(invite), { onSuccess: open }));
  const error = joinErrorMessage(join.error);
  return (
    <form className="grid gap-4.5" noValidate onSubmit={submit}>
      <FormAlert message={join.isError ? error : undefined} />
      <FormField
        id="guild-invite"
        label="Invite code or link"
        autoComplete="off"
        placeholder="e.g. hTKzmak"
        error={form.formState.errors.invite?.message}
        {...form.register("invite")}
      />
      <Button type="submit" variant="destructive" size="lg" className={phoneButtonClass} disabled={join.isPending}>
        {join.isPending ? "Joining…" : "Join guild"}
      </Button>
    </form>
  );
}

/** The rail's "+" button: create a guild, or join one with an invite. */
export function AddGuildDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (open: boolean) => void }) {
  const close = () => onOpenChange(false);
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader icon={<Plus />}>
          <DialogTitle>Add a guild</DialogTitle>
          <DialogDescription>Start your own guild, or join one with an invite.</DialogDescription>
        </DialogHeader>
        <Tabs defaultValue="create" className="gap-5.5 max-md:gap-4.5 max-md:pb-1">
          <TabsList>
            <TabsTrigger value="create">Create</TabsTrigger>
            <TabsTrigger value="join">Join</TabsTrigger>
          </TabsList>
          <TabsContent value="create">
            <CreateGuildForm onDone={close} />
          </TabsContent>
          <TabsContent value="join">
            <JoinGuildForm onDone={close} />
          </TabsContent>
        </Tabs>
      </DialogContent>
    </Dialog>
  );
}
