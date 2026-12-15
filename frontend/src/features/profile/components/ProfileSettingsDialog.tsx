import { zodResolver } from "@hookform/resolvers/zod";
import { ImageUp, UserRound } from "lucide-react";
import { useRef, useState } from "react";
import { useForm, useWatch } from "react-hook-form";
import { z } from "zod";
import { ApiRequestError, applyFieldErrors } from "@/shared/api/errors";
import { useSession } from "@/shared/api/session";
import { tintFor } from "@/shared/lib/tint";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/shared/ui/dialog";
import { FieldError, FormAlert, FormField } from "@/shared/ui/form-field";
import { ImageCropDialog } from "@/shared/ui/image-crop-dialog";
import { Label } from "@/shared/ui/label";
import { Textarea } from "@/shared/ui/textarea";
import {
  type Profile,
  type ProfileImageSlot,
  useMyProfile,
  useRemoveProfileImage,
  useSaveProfile,
  useSetProfileImage,
} from "../api";
import { displayNameOf, profileErrorMessage, visibleLength } from "../lib";
import { ProfileAvatar } from "./UserAvatar";

const NAME_MAX = 32;
const BIO_MAX = 190;
const CONTROL = /\p{Cc}/u;

/** The service's limits per slot (services/profile README, "Configuration"); it judges the real file again on commit. */
const IMAGE_RULES = {
  avatar: { maxBytes: 10 * 1024 * 1024, maxPixels: 1024, aspect: 1, label: "Avatar" },
  banner: { maxBytes: 10 * 1024 * 1024, maxPixels: 2048, aspect: 5 / 4, label: "Banner" },
} as const;
const IMAGE_TYPES = ["image/jpeg", "image/png", "image/webp"];

const schema = z.object({
  displayName: z
    .string()
    .trim()
    .min(1, "Give yourself a display name.")
    .refine((value) => visibleLength(value) <= NAME_MAX, `At most ${NAME_MAX} characters.`)
    .refine((value) => !CONTROL.test(value), "No line breaks or control characters."),
  bio: z
    .string()
    .trim()
    .refine((value) => visibleLength(value) <= BIO_MAX, `At most ${BIO_MAX} characters.`)
    .refine((value) => !CONTROL.test(value), "No line breaks: the bio is a single line."),
});

/** Picks a file for one slot, has it cropped to the slot's shape, checks what the browser can check, then uploads it. */
function useImageSlot(slot: ProfileImageSlot) {
  const input = useRef<HTMLInputElement>(null);
  const [localError, setLocalError] = useState<string>();
  const set = useSetProfileImage(slot);
  const remove = useRemoveProfileImage(slot);
  const rules = IMAGE_RULES[slot];
  const [cropping, setCropping] = useState<File>();

  const pick = (file: File | undefined) => {
    setLocalError(undefined);
    set.reset();
    remove.reset();
    if (!file) return;
    if (!IMAGE_TYPES.includes(file.type)) return setLocalError("Use a JPEG, PNG or WebP image.");
    setCropping(file);
  };
  // the size limit applies to what is uploaded: the cropped, scaled-down file
  const upload = (cropped: File) => {
    setCropping(undefined);
    if (cropped.size > rules.maxBytes)
      return setLocalError(`The image must be ${rules.maxBytes / 1024 / 1024} MB or smaller.`);
    set.mutate(cropped);
  };
  const failure = set.isError ? set.error : remove.isError ? remove.error : undefined;
  const error = localError ?? (failure ? profileErrorMessage(failure) : undefined);

  const fileInput = (
    <input
      ref={input}
      type="file"
      accept={IMAGE_TYPES.join(",")}
      className="hidden"
      data-testid={`profile-${slot}-input`}
      onChange={(e) => {
        pick(e.target.files?.[0]);
        e.target.value = "";
      }}
    />
  );
  const cropDialog = (
    <ImageCropDialog
      file={cropping}
      aspect={rules.aspect}
      round={slot === "avatar"}
      maxPixels={rules.maxPixels}
      title={`Crop your ${rules.label.toLowerCase()}`}
      onCancel={() => setCropping(undefined)}
      onCrop={upload}
    />
  );
  return { set, remove, error, rules, fileInput, cropDialog, choose: () => input.current?.click() };
}

function ImageControls({ slot, hasImage }: { slot: ProfileImageSlot; hasImage: boolean }) {
  const image = useImageSlot(slot);
  const busy = image.set.isPending || image.remove.isPending;
  return (
    <div className="grid content-start gap-1.5">
      <span className="text-faint-foreground font-sans text-[0.6875rem] font-bold tracking-[0.08em] uppercase">
        {image.rules.label}
      </span>
      <div className="flex gap-1.5">
        <Button type="button" variant="info" size="sm" disabled={busy} onClick={image.choose}>
          <ImageUp /> {image.set.isPending ? "Uploading…" : hasImage ? "Change" : "Upload"}
        </Button>
        {hasImage && (
          <Button type="button" variant="ghost" size="sm" disabled={busy} onClick={() => image.remove.mutate()}>
            {image.remove.isPending ? "Removing…" : "Remove"}
          </Button>
        )}
      </div>
      <p className="text-muted-foreground text-xs">
        JPEG, PNG or WebP. You crop it next; it is saved at up to {image.rules.maxPixels} pixels wide.
      </p>
      <FormAlert message={image.error} />
      {image.fileInput}
      {image.cropDialog}
    </div>
  );
}

/** How others see the profile: the banner with the avatar over its lower edge, then name and bio. */
function Preview({ profile, userId, name, bio }: { profile: Profile; userId?: string; name: string; bio: string }) {
  return (
    <div className="bg-background overflow-hidden rounded-2xl">
      <div
        className={cn("aspect-[5/4] bg-cover bg-center", !profile.bannerUrl && tintFor(userId))}
        style={profile.bannerUrl ? { backgroundImage: `url("${profile.bannerUrl}")` } : undefined}
        data-testid="profile-banner-preview"
      />
      <div className="px-4 pb-4">
        <ProfileAvatar
          name={name}
          avatarUrl={profile.avatarUrl}
          seed={userId}
          className="border-background -mt-10 size-20 border-[5px] text-2xl"
        />
        <div className="font-display mt-2 truncate text-lg font-bold">{name}</div>
        {bio && <p className="text-muted-foreground mt-0.5 text-sm break-words">{bio}</p>}
      </div>
    </div>
  );
}

function ProfileForm({ profile }: { profile: Profile }) {
  const userId = useSession((s) => s.userId) ?? undefined;
  const save = useSaveProfile();
  const form = useForm({
    resolver: zodResolver(schema),
    defaultValues: { displayName: profile.displayName ?? "", bio: profile.bio ?? "" },
  });
  const { errors, isDirty } = form.formState;
  const [displayName, bio] = useWatch({ control: form.control, name: ["displayName", "bio"] });

  const submit = form.handleSubmit((values) =>
    save.mutate(values, {
      onSuccess: (saved) => form.reset({ displayName: saved.displayName ?? "", bio: saved.bio ?? "" }),
      onError: (error) =>
        error instanceof ApiRequestError && applyFieldErrors(error, ["displayName", "bio"], form.setError),
    }),
  );

  return (
    <div className="grid gap-4.5">
      <Preview
        profile={profile}
        userId={userId}
        name={displayName.trim() || displayNameOf(profile, userId)}
        bio={bio.trim()}
      />
      <div className="grid grid-cols-2 gap-4">
        <ImageControls slot="avatar" hasImage={!!profile.avatarUrl} />
        <ImageControls slot="banner" hasImage={!!profile.bannerUrl} />
      </div>
      <form className="grid gap-4.5" noValidate onSubmit={submit}>
        <FormAlert message={save.isError ? profileErrorMessage(save.error) : undefined} />
        <FormField
          id="profile-display-name"
          label="Display name"
          autoComplete="nickname"
          error={errors.displayName?.message}
          {...form.register("displayName")}
        />
        <div className="grid gap-2">
          <div className="flex items-baseline justify-between">
            <Label htmlFor="profile-bio">Bio</Label>
            <span className="text-faint-foreground text-xs tabular-nums">
              {visibleLength(bio.trim())}/{BIO_MAX}
            </span>
          </div>
          <Textarea
            id="profile-bio"
            rows={3}
            aria-invalid={errors.bio ? true : undefined}
            // The service keeps the bio on one line, so Enter saves instead of adding a line break.
            onKeyDown={(e) => {
              if (e.key === "Enter") {
                e.preventDefault();
                void submit();
              }
            }}
            {...form.register("bio")}
          />
          {errors.bio?.message && <FieldError>{errors.bio.message}</FieldError>}
        </div>
        <div className="flex justify-end gap-2">
          {isDirty && (
            <Button type="button" variant="ghost" size="lg" onClick={() => form.reset()}>
              Reset
            </Button>
          )}
          <Button type="submit" size="lg" disabled={!isDirty || save.isPending}>
            {save.isPending ? "Saving…" : "Save changes"}
          </Button>
        </div>
      </form>
    </div>
  );
}

/** The signed-in user's profile: display name, bio, avatar and banner. */
export function ProfileSettingsDialog({
  open,
  onOpenChange,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const profile = useMyProfile();
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="content-start sm:max-w-150">
        <DialogHeader icon={<UserRound />} tone="violet">
          <DialogTitle>Profile</DialogTitle>
          <DialogDescription>How other people see you in Chatter.</DialogDescription>
        </DialogHeader>
        {profile.data ? (
          <ProfileForm profile={profile.data} />
        ) : profile.isError ? (
          <FormAlert message="Could not load your profile." />
        ) : (
          <p className="text-muted-foreground text-sm">Loading…</p>
        )}
      </DialogContent>
    </Dialog>
  );
}
