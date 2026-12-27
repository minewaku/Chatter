import { zodResolver } from "@hookform/resolvers/zod";
import { Hash, Trash2 } from "lucide-react";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { useNavigate } from "react-router";
import { z } from "zod";
import { paths } from "@/shared/paths";
import { type Channel, guildErrorMessage } from "@/features/guilds";
import { ApiRequestError, applyFieldErrors } from "@/shared/api/errors";
import { useIsPhone } from "@/shared/hooks/useIsPhone";
import { toast } from "@/shared/lib/toast";
import { cn } from "@/shared/lib/utils";
import { Button, phoneButtonClass } from "@/shared/ui/button";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { FieldError, FormAlert, FormField } from "@/shared/ui/form-field";
import { Label } from "@/shared/ui/label";
import { Textarea } from "@/shared/ui/textarea";
import { useCreateChannel, useDeleteChannel, useUpdateChannel } from "../api";

const schema = z.object({
  name: z.string().trim().min(1, "Give the channel a name.").max(100, "At most 100 characters."),
  topic: z.string().trim().max(1024, "At most 1024 characters."),
});
type Values = z.infer<typeof schema>;

function ChannelForm({
  defaults,
  submitLabel,
  pending,
  error,
  onSubmit,
  extra,
}: {
  defaults: Values;
  submitLabel: string;
  pending: boolean;
  error: unknown;
  onSubmit: (values: Values, setFieldErrors: (error: ApiRequestError) => void) => void;
  extra?: React.ReactNode;
}) {
  const form = useForm({ resolver: zodResolver(schema), defaultValues: defaults });
  const { errors } = form.formState;
  const phone = useIsPhone();
  const setFieldErrors = (e: ApiRequestError) => applyFieldErrors(e, ["name", "topic"], form.setError);
  return (
    <form
      className="grid gap-4.5"
      noValidate
      onSubmit={form.handleSubmit((values) => onSubmit(values, setFieldErrors))}
    >
      <FormAlert message={error ? guildErrorMessage(error) : undefined} />
      <FormField
        id="channel-name"
        label="Channel name"
        autoComplete="off"
        // on a phone the keyboard waits for a tap, so it does not cover the sheet
        autoFocus={!phone}
        error={errors.name?.message}
        {...form.register("name")}
      />
      <div className="grid gap-2">
        <Label htmlFor="channel-topic">Topic</Label>
        <Textarea id="channel-topic" rows={2} placeholder="What is this channel about?" {...form.register("topic")} />
        {errors.topic?.message && <FieldError>{errors.topic.message}</FieldError>}
      </div>
      <DialogFooter className="max-md:gap-3.5 md:justify-between">
        {extra}
        <Button type="submit" size="lg" className={cn(phoneButtonClass, !extra && "w-full")} disabled={pending}>
          {submitLabel}
        </Button>
      </DialogFooter>
    </form>
  );
}

type DialogProps = { open: boolean; onOpenChange: (open: boolean) => void };

export function CreateChannelDialog({
  guildId,
  open,
  onOpenChange,
  onCreated,
}: DialogProps & { guildId: string; onCreated?: () => void }) {
  const navigate = useNavigate();
  const create = useCreateChannel(guildId);
  return (
    <Dialog open={open} onOpenChange={(next) => (create.reset(), onOpenChange(next))}>
      <DialogContent>
        <DialogHeader icon={<Hash />}>
          <DialogTitle>Create a channel</DialogTitle>
          <DialogDescription>Every member of the guild can read and write in it.</DialogDescription>
        </DialogHeader>
        {open && (
          <ChannelForm
            defaults={{ name: "", topic: "" }}
            submitLabel={create.isPending ? "Creating…" : "Create channel"}
            pending={create.isPending}
            error={
              create.isError && !(create.error instanceof ApiRequestError && create.error.fieldErrors.length)
                ? create.error
                : undefined
            }
            onSubmit={(values, setFieldErrors) =>
              create.mutate(
                { name: values.name, topic: values.topic || undefined },
                {
                  onSuccess: (channel) => {
                    toast.success("Channel created", { description: `#${channel.name} is ready.` });
                    onOpenChange(false);
                    if (channel.id) navigate(paths.channel(guildId, channel.id));
                    onCreated?.();
                  },
                  onError: (e) => e instanceof ApiRequestError && setFieldErrors(e),
                },
              )
            }
          />
        )}
      </DialogContent>
    </Dialog>
  );
}

export function EditChannelDialog({ channel, open, onOpenChange }: DialogProps & { channel: Channel }) {
  const guildId = channel.guildId ?? "";
  const channelId = channel.id ?? "";
  const navigate = useNavigate();
  const update = useUpdateChannel(guildId, channelId);
  const remove = useDeleteChannel(guildId, channelId);
  const [confirming, setConfirming] = useState(false);
  return (
    <>
      <Dialog open={open} onOpenChange={(next) => (update.reset(), onOpenChange(next))}>
        <DialogContent>
          <DialogHeader icon={<Hash />}>
            <DialogTitle>Edit channel</DialogTitle>
            <DialogDescription>#{channel.name}</DialogDescription>
          </DialogHeader>
          {open && (
            <ChannelForm
              defaults={{ name: channel.name ?? "", topic: channel.topic ?? "" }}
              submitLabel={update.isPending ? "Saving…" : "Save changes"}
              pending={update.isPending}
              error={
                update.isError && !(update.error instanceof ApiRequestError && update.error.fieldErrors.length)
                  ? update.error
                  : undefined
              }
              onSubmit={(values, setFieldErrors) =>
                // An empty topic clears it.
                update.mutate(values, {
                  onSuccess: (channel) => {
                    toast.success("Channel saved", { description: `#${channel.name}` });
                    onOpenChange(false);
                  },
                  onError: (e) => e instanceof ApiRequestError && setFieldErrors(e),
                })
              }
              extra={
                <Button
                  type="button"
                  variant="destructive-outline"
                  size="lg"
                  className={`${phoneButtonClass} max-md:border-destructive-border max-md:bg-destructive-surface`}
                  onClick={() => setConfirming(true)}
                >
                  <Trash2 /> Delete channel
                </Button>
              }
            />
          )}
        </DialogContent>
      </Dialog>
      <ConfirmDialog
        open={confirming}
        onOpenChange={setConfirming}
        title={`Delete #${channel.name}?`}
        description="Every message in it is deleted for everyone. This cannot be undone."
        confirmLabel="Delete channel"
        icon={<Trash2 />}
        pending={remove.isPending}
        error={remove.isError ? guildErrorMessage(remove.error) : undefined}
        onConfirm={() =>
          remove.mutate(undefined, {
            onSuccess: () => {
              toast.success("Channel deleted");
              setConfirming(false);
              onOpenChange(false);
              navigate(paths.guild(guildId), { replace: true });
            },
          })
        }
      />
    </>
  );
}
