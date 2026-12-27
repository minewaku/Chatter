import { zodResolver } from "@hookform/resolvers/zod";
import { Crown, ImageUp, SlidersHorizontal, Trash2 } from "lucide-react";
import { useRef, useState } from "react";
import { useForm } from "react-hook-form";
import { useNavigate } from "react-router";
import { z } from "zod";
import { UserAvatar, UserName, useDisplayName } from "@/features/profile";
import { paths } from "@/shared/paths";
import { ApiRequestError, applyFieldErrors } from "@/shared/api/errors";
import { useSession } from "@/shared/api/session";
import { toast } from "@/shared/lib/toast";
import { Button, phoneButtonClass } from "@/shared/ui/button";
import { ConfirmDialog } from "@/shared/ui/confirm-dialog";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { phoneSaveBarClass } from "@/shared/ui/dialog-parts";
import { FieldError, FormAlert, FormField } from "@/shared/ui/form-field";
import { ImageCropDialog } from "@/shared/ui/image-crop-dialog";
import { Label } from "@/shared/ui/label";
import { NativeSelect } from "@/shared/ui/native-select";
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

const ICON_TYPES = ["image/jpeg", "image/png", "image/webp"];
const ICON_MAX_BYTES = 10 * 1024 * 1024;
const ICON_MAX_PIXELS = 1024;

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
  const [cropping, setCropping] = useState<File>();

  const pick = (file: File | undefined) => {
    setLocalError(undefined);
    if (!file) return;
    if (!ICON_TYPES.includes(file.type)) return setLocalError("Use a JPEG, PNG or WebP image.");
    setCropping(file);
  };
  // the size limit applies to what is uploaded: the cropped, scaled-down square
  const upload = (cropped: File) => {
    setCropping(undefined);
    if (cropped.size > ICON_MAX_BYTES) return setLocalError("The image must be 10 MB or smaller.");
    setIcon.mutate(cropped, { onSuccess: () => toast.success("Guild icon updated") });
  };
  const error =
    localError ??
    (setIcon.isError
      ? guildErrorMessage(setIcon.error)
      : removeIcon.isError
        ? guildErrorMessage(removeIcon.error)
        : undefined);

  return (
    <div className="bg-background flex items-center gap-4.5 rounded-2xl p-4 max-md:gap-4 max-md:bg-transparent max-md:p-0">
      <div className="rounded-squircle flex size-20 shrink-0 -rotate-6 items-center justify-center overflow-hidden max-md:size-21 max-md:rotate-0">
        <GuildIcon guild={guild} className="text-[1.75rem]" />
      </div>
      <div className="grid gap-2">
        <div className="flex gap-2">
          <Button
            type="button"
            variant="info"
            className="max-md:bg-secondary max-md:text-foreground max-md:text-ui max-md:h-11 max-md:rounded-xl"
            disabled={setIcon.isPending}
            onClick={() => input.current?.click()}
          >
            <ImageUp /> {setIcon.isPending ? "Uploading…" : "Upload icon"}
          </Button>
          {guild.iconId && (
            <Button
              type="button"
              variant="ghost"
              className="max-md:h-11 max-md:px-3"
              disabled={removeIcon.isPending}
              onClick={() => removeIcon.mutate(undefined, { onSuccess: () => toast.success("Guild icon removed") })}
            >
              Remove
            </Button>
          )}
        </div>
        <p className="text-muted-foreground text-xs">
          JPEG, PNG or WebP. You crop it to a square next; it is saved at up to {ICON_MAX_PIXELS}×{ICON_MAX_PIXELS}.
        </p>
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
      <ImageCropDialog
        file={cropping}
        aspect={1}
        maxPixels={ICON_MAX_PIXELS}
        title="Crop the guild icon"
        onCancel={() => setCropping(undefined)}
        onCrop={upload}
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
      onSuccess: (saved) => {
        form.reset({ name: saved.name ?? "", description: saved.description ?? "" });
        toast.success("Guild settings saved");
      },
      onError: (error) =>
        error instanceof ApiRequestError && applyFieldErrors(error, ["name", "description"], form.setError),
    }),
  );
  const { errors, isDirty } = form.formState;
  return (
    <div className="grid gap-4.5 max-md:flex max-md:flex-1 max-md:shrink-0 max-md:flex-col max-md:gap-5">
      <IconPicker guild={guild} />
      <form
        className="grid gap-4.5 max-md:flex max-md:flex-1 max-md:flex-col max-md:gap-5"
        noValidate
        onSubmit={submit}
      >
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
            className="min-h-23.5"
            aria-invalid={errors.description ? true : undefined}
            {...form.register("description")}
          />
          {errors.description?.message && <FieldError>{errors.description.message}</FieldError>}
        </div>
        <div className={`flex justify-end ${phoneSaveBarClass}`}>
          <Button type="submit" size="lg" className={phoneButtonClass} disabled={!isDirty || update.isPending}>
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
    <ul className="grid gap-1.5 max-md:shrink-0 max-md:gap-2 max-md:pb-5 md:max-h-80 md:overflow-y-auto">
      {bans.data.map((ban) => (
        <li
          key={ban.userId}
          className="bg-background flex items-center gap-3 rounded-lg px-3 py-2.5 max-md:min-h-16 max-md:rounded-2xl max-md:py-2 max-md:pr-2.5 max-md:pl-3.5"
        >
          <UserAvatar userId={ban.userId} className="size-9 max-md:size-9.5" />
          <div className="min-w-0 flex-1">
            <div className="text-ui truncate font-semibold max-md:text-base">
              <UserName userId={ban.userId} />
            </div>
            <div className="text-muted-foreground truncate text-xs max-md:text-[0.8125rem]">
              {ban.reason || "No reason given"}
            </div>
          </div>
          <Button
            variant="secondary"
            size="sm"
            className="max-md:h-11 max-md:rounded-xl max-md:px-4 max-md:font-bold"
            disabled={unban.isPending}
            onClick={() => {
              const userId = ban.userId;
              if (!userId) return;
              unban.mutate(userId, {
                onSuccess: () =>
                  toast.success("Ban lifted", {
                    description: (
                      <>
                        <UserName userId={userId} /> can join again with an invite.
                      </>
                    ),
                  }),
                onError: (error) => toast.error("Couldn't lift the ban", { description: guildErrorMessage(error) }),
              });
            }}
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
    <div className="grid gap-4 max-md:shrink-0 max-md:gap-5 max-md:pb-5">
      <section className="bg-background max-md:bg-ink grid gap-3 rounded-2xl p-4.5 max-md:gap-3.5 max-md:px-4">
        <h3 className="text-[1.0625rem] font-bold">Transfer ownership</h3>
        <p className="text-muted-foreground text-sm max-md:-mt-2.5">
          The new owner gets every owner right; you stay a member.
        </p>
        <div className="flex gap-2.5 max-md:flex-col max-md:gap-3.5">
          <NativeSelect
            aria-label="New owner"
            className="bg-popover max-md:bg-background flex-1 max-md:flex-none"
            value={target}
            onChange={(e) => setTarget(e.target.value)}
          >
            <option value="">Choose a member…</option>
            {members.map((m) => (
              <MemberOption key={m.userId} userId={m.userId ?? ""} />
            ))}
          </NativeSelect>
          <Button
            variant="owner-outline"
            className={`h-11.5 ${phoneButtonClass}`}
            disabled={!target}
            onClick={() => setConfirm("transfer")}
          >
            Transfer
          </Button>
        </div>
      </section>
      <section className="bg-destructive-surface border-destructive-border flex items-center gap-4 rounded-2xl border p-4.5 max-md:flex-col max-md:items-stretch max-md:gap-3.5 max-md:px-4">
        <div className="grid flex-1 gap-1.5">
          <h3 className="text-pink-soft text-[1.0625rem] font-bold">Delete guild</h3>
          <p className="text-destructive-surface-foreground text-sm">
            Deletes every channel and message. This cannot be undone.
          </p>
        </div>
        <Button
          variant="destructive"
          size="lg"
          className={`${phoneButtonClass} max-md:shadow-none`}
          onClick={() => setConfirm("delete")}
        >
          <Trash2 /> Delete guild
        </Button>
      </section>

      <ConfirmDialog
        open={confirm === "transfer"}
        onOpenChange={(open) => !open && setConfirm(null)}
        title="Transfer ownership?"
        description={
          <>
            <UserName userId={target} /> becomes the owner of {guild.name}. You cannot undo this yourself.
          </>
        }
        confirmLabel="Transfer ownership"
        icon={<Crown />}
        tone="owner"
        pending={transfer.isPending}
        error={transfer.isError ? guildErrorMessage(transfer.error) : undefined}
        onConfirm={() =>
          transfer.mutate(target, {
            onSuccess: () => {
              toast.owner("Ownership transferred", {
                description: (
                  <>
                    <UserName userId={target} /> now owns {guild.name}.
                  </>
                ),
              });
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
        icon={<Trash2 />}
        pending={remove.isPending}
        error={remove.isError ? guildErrorMessage(remove.error) : undefined}
        onConfirm={() =>
          remove.mutate(undefined, {
            onSuccess: () => {
              toast.success(`${guild.name} was deleted`);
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
      <DialogContent phone="screen" className="content-start md:max-w-150">
        <DialogHeader icon={<SlidersHorizontal />} tone="violet">
          <DialogTitle>Guild settings</DialogTitle>
          <DialogDescription>{guild.name}</DialogDescription>
        </DialogHeader>
        <Tabs defaultValue="overview" className="gap-5.5">
          <TabsList>
            <TabsTrigger value="overview">Overview</TabsTrigger>
            <TabsTrigger value="bans">Bans</TabsTrigger>
            <TabsTrigger value="ownership">Ownership</TabsTrigger>
          </TabsList>
          <TabsContent value="overview">
            <OverviewTab guild={guild} />
          </TabsContent>
          <TabsContent value="bans">
            <BansTab guildId={guild.id ?? ""} />
          </TabsContent>
          <TabsContent value="ownership">
            <OwnershipTab guild={guild} onClose={() => onOpenChange(false)} />
          </TabsContent>
        </Tabs>
      </DialogContent>
    </Dialog>
  );
}
