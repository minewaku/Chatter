import { zodResolver } from "@hookform/resolvers/zod";
import { ImageUp } from "lucide-react";
import { useRef, useState } from "react";
import { useForm, useWatch } from "react-hook-form";
import { z } from "zod";
import { ApiRequestError, applyFieldErrors } from "@/shared/api/errors";
import { useSession } from "@/shared/api/session";
import { toast } from "@/shared/lib/toast";
import { Button, phoneButtonClass } from "@/shared/ui/button";
import { phoneSaveBarClass } from "@/shared/ui/dialog-parts";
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
import { ProfileCard } from "./ProfileCard";

const NAME_MAX = 32;
const BIO_MAX = 190;
const CONTROL = /\p{Cc}/u;

/** The service's limits per slot (services/profile README, "Configuration"); it judges the real file again on commit. */
const IMAGE_RULES = {
  avatar: { maxBytes: 10 * 1024 * 1024, maxPixels: 1024, aspect: 1, label: "Avatar" },
  banner: { maxBytes: 10 * 1024 * 1024, maxPixels: 2048, aspect: 5 / 2, label: "Banner" },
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
    set.mutate(cropped, { onSuccess: () => toast.success(`${rules.label} updated`) });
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
      <span className="text-faint-foreground font-sans text-[0.6875rem] font-bold tracking-[0.08em] uppercase max-md:hidden">
        {image.rules.label}
      </span>
      <div className="flex gap-1.5 max-md:flex-col">
        <Button
          type="button"
          variant="info"
          size="sm"
          className="max-md:bg-secondary max-md:text-foreground max-md:h-11.5 max-md:rounded-xl"
          disabled={busy}
          onClick={image.choose}
        >
          <ImageUp className="max-md:hidden" /> {image.set.isPending ? "Uploading…" : hasImage ? "Change" : "Upload"}
          {!image.set.isPending && <span className="-ml-0.5 md:hidden">{slot}</span>}
        </Button>
        {hasImage && (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            className="max-md:h-11"
            disabled={busy}
            onClick={() =>
              image.remove.mutate(undefined, { onSuccess: () => toast.success(`${image.rules.label} removed`) })
            }
          >
            {image.remove.isPending ? "Removing…" : "Remove"}
            <span className="-ml-0.5 md:hidden">{slot}</span>
          </Button>
        )}
      </div>
      <p className="text-muted-foreground text-xs max-md:hidden">
        JPEG, PNG or WebP. You crop it next; it is saved at up to {image.rules.maxPixels} pixels wide.
      </p>
      <FormAlert message={image.error} />
      {image.fileInput}
      {image.cropDialog}
    </div>
  );
}

/** How others see the profile: the same card, at the same width, as the popover they open (on a phone as wide as the page). */
function Preview({ profile, userId, name, bio }: { profile: Profile; userId?: string; name: string; bio: string }) {
  return (
    <div className="bg-popover border-input rounded-shell max-md:bg-background mx-auto w-80 overflow-hidden border max-md:w-full max-md:shrink-0 max-md:border-0">
      <ProfileCard
        userId={userId}
        name={name}
        bio={bio}
        avatarUrl={profile.avatarUrl}
        bannerUrl={profile.bannerUrl}
        online
        compact
      />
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
      onSuccess: (saved) => {
        form.reset({ displayName: saved.displayName ?? "", bio: saved.bio ?? "" });
        toast.success("Profile saved", { description: "Everyone now sees your changes." });
      },
      onError: (error) =>
        error instanceof ApiRequestError && applyFieldErrors(error, ["displayName", "bio"], form.setError),
    }),
  );

  return (
    <div className="grid gap-4.5 max-md:flex max-md:flex-1 max-md:shrink-0 max-md:flex-col max-md:gap-5">
      <Preview
        profile={profile}
        userId={userId}
        name={displayName.trim() || displayNameOf(profile, userId)}
        bio={bio.trim()}
      />
      <div className="grid grid-cols-2 gap-4 max-md:gap-2.5">
        <ImageControls slot="avatar" hasImage={!!profile.avatarUrl} />
        <ImageControls slot="banner" hasImage={!!profile.bannerUrl} />
      </div>
      <form
        className="grid gap-4.5 max-md:flex max-md:flex-1 max-md:flex-col max-md:gap-5"
        noValidate
        onSubmit={submit}
      >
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
        <div className={`flex justify-end gap-2 ${phoneSaveBarClass}`}>
          {isDirty && (
            <Button
              type="button"
              variant="ghost"
              size="lg"
              className="max-md:h-12.5 max-md:text-base max-md:font-bold"
              onClick={() => form.reset()}
            >
              Reset
            </Button>
          )}
          <Button
            type="submit"
            size="lg"
            className={`${phoneButtonClass} max-md:flex-1`}
            disabled={!isDirty || save.isPending}
          >
            {save.isPending ? "Saving…" : "Save changes"}
          </Button>
        </div>
      </form>
    </div>
  );
}

/** The signed-in user's profile: display name, bio, avatar and banner. */
export function ProfileSettings() {
  const profile = useMyProfile();
  if (profile.data) return <ProfileForm profile={profile.data} />;
  if (profile.isError) return <FormAlert message="Could not load your profile." />;
  return <p className="text-muted-foreground text-sm">Loading…</p>;
}
