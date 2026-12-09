import { zodResolver } from "@hookform/resolvers/zod";
import { ImageUp, Trash2 } from "lucide-react";
import { useRef, useState } from "react";
import { useForm } from "react-hook-form";
import { useNavigate } from "react-router";
import { z } from "zod";
import { paths } from "@/app/paths";
import { ApiRequestError, applyFieldErrors } from "@/shared/api/errors";
import { useSession } from "@/shared/api/session";
import { Button } from "@/shared/ui/button";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { FormAlert, FormField } from "@/shared/ui/form-field";
import { Label } from "@/shared/ui/label";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/shared/ui/tabs";
import { Textarea } from "@/shared/ui/textarea";
import {
  type Guild,
  useBans,
  useDeleteGuild,
  useMembers,
  useRemoveGuildIcon,
  useSetGuildIcon,
  useTransferOwnership,
  useUnban,
  useUpdateGuild,
} from "../api";
import { guildErrorMessage } from "../lib";
import { GuildIcon } from "./GuildIcon";
import { useDisplayName } from "../useDisplayName";
import { MemberAvatar, MemberName } from "./MemberName";

const ICON_TYPES = ["image/jpeg", "image/png", "image/webp"];
const ICON_MAX_BYTES = 5 * 1024 * 1024;

const overviewSchema = z.object({
  name: z.string().trim().min(1, "Give the guild a name.").max(100, "At most 100 characters."),
  description: z.string().trim().max(1000, "At most 1000 characters."),
});

function IconPicker({ guild }: { guild: Guild }) {
  const guildId = guild.id ?? "";
  const input = useRef<HTMLInputElement>(null);
  const [localError, setLocalError] = useState<string>();
  const setIcon = useSetGuildIcon(guildId);
  const removeIcon = useRemoveGuildIcon(guildId);

  const pick = (file: File | undefined) => {
    setLocalError(undefined);
    if (!file) return;
    if (!ICON_TYPES.includes(file.type)) return setLocalError("Use a JPEG, PNG or WebP image.");
    if (file.size > ICON_MAX_BYTES) return setLocalError("The image must be 5 MB or smaller.");
    setIcon.mutate(file);
  };
  const error =
    localError ??
    (setIcon.isError
      ? guildErrorMessage(setIcon.error)
      : removeIcon.isError
        ? guildErrorMessage(removeIcon.error)
        : undefined);

  return (
    <div className="flex items-center gap-4">
      <div className="bg-secondary flex size-20 shrink-0 items-center justify-center overflow-hidden rounded-2xl">
        <GuildIcon guild={guild} className="text-xl" />
      </div>
      <div className="grid gap-2">
        <div className="flex gap-2">
          <Button
            type="button"
            variant="secondary"
            size="sm"
            disabled={setIcon.isPending}
            onClick={() => input.current?.click()}
          >
            <ImageUp /> {setIcon.isPending ? "Uploading…" : "Upload icon"}
          </Button>
          {guild.iconId && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              disabled={removeIcon.isPending}
              onClick={() => removeIcon.mutate()}
            >
              Remove
            </Button>
          )}
        </div>
        <p className="text-muted-foreground text-xs">JPEG, PNG or WebP, up to 5 MB and 1024×1024.</p>
        <FormAlert message={error} />
      </div>
      <input
        ref={input}
        type="file"
        accept={ICON_TYPES.join(",")}
        className="hidden"
        data-testid="guild-icon-input"
        onChange={(e) => {
          pick(e.target.files?.[0]);
          e.target.value = "";
        }}
      />
    </div>
  );
}

function OverviewTab({ guild }: { guild: Guild }) {
  const update = useUpdateGuild(guild.id ?? "");
  const form = useForm({
    resolver: zodResolver(overviewSchema),
    defaultValues: { name: guild.name ?? "", description: guild.description ?? "" },
  });
  const submit = form.handleSubmit((values) =>
    update.mutate(values, {
      onSuccess: (saved) => form.reset({ name: saved.name ?? "", description: saved.description ?? "" }),
      onError: (error) =>
        error instanceof ApiRequestError && applyFieldErrors(error, ["name", "description"], form.setError),
    }),
  );
  const { errors, isDirty } = form.formState;
  return (
    <div className="grid gap-5">
      <IconPicker guild={guild} />
      <form className="grid gap-4" noValidate onSubmit={submit}>
        <FormAlert message={update.isError ? guildErrorMessage(update.error) : undefined} />
        <FormField
          id="settings-guild-name"
          label="Guild name"
          error={errors.name?.message}
          {...form.register("name")}
        />
        <div className="grid gap-2">
          <Label htmlFor="settings-guild-description">Description</Label>
          <Textarea
            id="settings-guild-description"
            rows={3}
            aria-invalid={errors.description ? true : undefined}
            {...form.register("description")}
          />
          {errors.description && <p className="text-destructive text-sm">{errors.description.message}</p>}
        </div>
        <div className="flex justify-end">
          <Button type="submit" disabled={!isDirty || update.isPending}>
            {update.isPending ? "Saving…" : "Save changes"}
          </Button>
        </div>
      </form>
    </div>
  );
}

function BansTab({ guildId }: { guildId: string }) {
  const bans = useBans(guildId);
  const unban = useUnban(guildId);
  if (bans.isPending) return <p className="text-muted-foreground text-sm">Loading…</p>;
  if (!bans.data?.length) return <p className="text-muted-foreground text-sm">Nobody is banned.</p>;
  return (
    <ul className="grid max-h-80 gap-1 overflow-y-auto">
      {bans.data.map((ban) => (
        <li key={ban.userId} className="flex items-center gap-3 rounded-md px-2 py-1.5 text-sm">
          <MemberAvatar userId={ban.userId} />
          <div className="min-w-0 flex-1">
            <div className="truncate font-medium">
              <MemberName userId={ban.userId} />
            </div>
            <div className="text-muted-foreground truncate text-xs">{ban.reason || "No reason given"}</div>
          </div>
          <Button
            variant="secondary"
            size="sm"
            disabled={unban.isPending}
            onClick={() => ban.userId && unban.mutate(ban.userId)}
          >
            Lift ban
          </Button>
        </li>
      ))}
    </ul>
  );
}

/** `<option>` only takes plain text, so the name is read here. */
function MemberOption({ userId }: { userId: string }) {
  return <option value={userId}>{useDisplayName(userId)}</option>;
}

function OwnershipTab({ guild, onClose }: { guild: Guild; onClose: () => void }) {
  const guildId = guild.id ?? "";
  const me = useSession((s) => s.userId);
  const navigate = useNavigate();
  const members = useMembers(guildId).data?.filter((m) => m.userId !== me) ?? [];
  const [target, setTarget] = useState("");
  const [confirm, setConfirm] = useState<"transfer" | "delete" | null>(null);
  const transfer = useTransferOwnership(guildId);
  const remove = useDeleteGuild(guildId);

  return (
    <div className="grid gap-6">
      <section className="grid gap-2">
        <h3 className="font-medium">Transfer ownership</h3>
        <p className="text-muted-foreground text-sm">The new owner gets every owner right; you stay a member.</p>
        <div className="flex gap-2">
          <select
            aria-label="New owner"
            className="border-input focus-visible:ring-ring/50 [&>option]:bg-popover h-9 min-w-0 flex-1 rounded-md border bg-transparent px-3 text-sm outline-none focus-visible:ring-[3px]"
            value={target}
            onChange={(e) => setTarget(e.target.value)}
          >
            <option value="">Choose a member…</option>
            {members.map((m) => (
              <MemberOption key={m.userId} userId={m.userId ?? ""} />
            ))}
          </select>
          <Button variant="secondary" disabled={!target} onClick={() => setConfirm("transfer")}>
            Transfer
          </Button>
        </div>
      </section>
      <section className="border-destructive/40 grid gap-2 rounded-md border p-4">
        <h3 className="font-medium">Delete guild</h3>
        <p className="text-muted-foreground text-sm">Deletes every channel and message. This cannot be undone.</p>
        <div>
          <Button variant="destructive" onClick={() => setConfirm("delete")}>
            <Trash2 /> Delete guild
          </Button>
        </div>
      </section>

      <ConfirmDialog
        open={confirm === "transfer"}
        onOpenChange={(open) => !open && setConfirm(null)}
        title="Transfer ownership?"
        description={
          <>
            <MemberName userId={target} /> becomes the owner of {guild.name}. You cannot undo this yourself.
          </>
        }
        confirmLabel="Transfer ownership"
        pending={transfer.isPending}
        error={transfer.isError ? guildErrorMessage(transfer.error) : undefined}
        onConfirm={() =>
          transfer.mutate(target, {
            onSuccess: () => {
              setConfirm(null);
              onClose();
            },
          })
        }
      />
      <ConfirmDialog
        open={confirm === "delete"}
        onOpenChange={(open) => !open && setConfirm(null)}
        title={`Delete ${guild.name}?`}
        description="Every channel and message in it is deleted for everyone. This cannot be undone."
        confirmLabel="Delete guild"
        pending={remove.isPending}
        error={remove.isError ? guildErrorMessage(remove.error) : undefined}
        onConfirm={() =>
          remove.mutate(undefined, {
            onSuccess: () => {
              setConfirm(null);
              onClose();
              navigate(paths.home, { replace: true });
            },
          })
        }
      />
    </div>
  );
}

/** Owner only: name, description and icon; bans; ownership transfer and deletion. */
export function GuildSettingsDialog({
  guild,
  open,
  onOpenChange,
}: {
  guild: Guild;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-xl">
        <DialogHeader>
          <DialogTitle>Guild settings</DialogTitle>
          <DialogDescription>{guild.name}</DialogDescription>
        </DialogHeader>
        <Tabs defaultValue="overview">
          <TabsList>
            <TabsTrigger value="overview">Overview</TabsTrigger>
            <TabsTrigger value="bans">Bans</TabsTrigger>
            <TabsTrigger value="ownership">Ownership</TabsTrigger>
          </TabsList>
          <TabsContent value="overview" className="pt-3">
            <OverviewTab guild={guild} />
          </TabsContent>
          <TabsContent value="bans" className="pt-3">
            <BansTab guildId={guild.id ?? ""} />
          </TabsContent>
          <TabsContent value="ownership" className="pt-3">
            <OwnershipTab guild={guild} onClose={() => onOpenChange(false)} />
          </TabsContent>
        </Tabs>
      </DialogContent>
    </Dialog>
  );
}
