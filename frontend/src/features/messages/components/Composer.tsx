import { ArrowDown, FileText, Loader2, Plus, SendHorizontal, X } from "lucide-react";
import { type ChangeEvent, type KeyboardEvent, type RefObject, useEffect, useRef, useState } from "react";
import { UserName, useDisplayName } from "@/features/profile";
import { useTypingAnnouncer, useTypingUsers } from "@/features/realtime";
import { useIsPhone } from "@/shared/hooks/useIsPhone";
import { nameTintFor } from "@/shared/lib/tint";
import { cn } from "@/shared/lib/utils";
import { Button } from "@/shared/ui/button";
import { newNonce, type SendInput, uploadAttachment, useJumpToPresent, useMessages } from "../api";
import type { Attachment, Message } from "../cache";
import { formatSize, mediaKind } from "../lib";
import { useHistoryState } from "../store";

const MAX_FILES = 10;
const MAX_BYTES = 25 * 1024 * 1024;
const MAX_LENGTH = 4000;

type Upload = {
  key: string;
  file: File;
  preview?: string;
  status: "uploading" | "done" | "failed";
  attachment?: Attachment;
};

const floatingClass = "bg-secondary/75 rounded-sm px-2.5 py-0.5 backdrop-blur-xs";

function TypingIndicator({ channelId }: { channelId: string }) {
  const users = useTypingUsers(channelId);
  const first = users[0];
  if (!first) return null;
  return (
    <div className={cn(floatingClass, "bg-secondary/55 text-label-foreground flex min-w-0 items-center gap-2")}>
      <span className="flex shrink-0 gap-[3px]" aria-hidden>
        <span className="bg-primary size-[5px] animate-pulse rounded-full" />
        <span className="bg-primary size-[5px] animate-pulse rounded-full opacity-60 [animation-delay:150ms]" />
        <span className="bg-primary size-[5px] animate-pulse rounded-full opacity-30 [animation-delay:300ms]" />
      </span>
      <span className="truncate">
        <strong className="text-foreground">
          <UserName userId={first} />
        </strong>
        {users.length === 1 ? " is typing…" : ` and ${users.length - 1} more are typing…`}
      </span>
    </div>
  );
}

/** While older history is shown: back to the newest messages, saying when new ones came in meanwhile. */
function JumpToPresent({ channelId }: { channelId: string }) {
  const { hasPreviousPage } = useMessages(channelId);
  const missed = useHistoryState((s) => !!s.missed[channelId]);
  const jump = useJumpToPresent(channelId);
  if (!hasPreviousPage) return null;
  return (
    <button
      type="button"
      onClick={() => void jump()}
      className="bg-primary text-ink max-md:shadow-pop-primary pointer-events-auto ml-auto flex shrink-0 items-center gap-1.5 rounded-sm px-2.5 py-0.5 font-bold hover:brightness-110 max-md:mx-auto max-md:mb-3 max-md:h-11 max-md:flex-row-reverse max-md:gap-2 max-md:rounded-xl max-md:pr-4.5 max-md:pl-3.5 max-md:text-sm"
    >
      {missed ? "New messages · Jump to present" : "Viewing older messages · Jump to present"}
      <ArrowDown className="size-3.5 max-md:size-4.5" strokeWidth={2.6} aria-hidden />
    </button>
  );
}

function UploadChip({ upload, onRemove }: { upload: Upload; onRemove: () => void }) {
  return (
    <div
      className={cn(
        "bg-muted border-input relative flex w-44 items-center gap-2.5 rounded-xl border p-2 pr-8 max-md:w-full max-md:p-1.5 max-md:pr-11",
        upload.status === "failed" && "border-destructive",
      )}
    >
      {upload.preview ? (
        upload.file.type.startsWith("video/") ? (
          <video src={upload.preview} muted preload="metadata" className="size-10 shrink-0 rounded-md object-cover" />
        ) : (
          <img src={upload.preview} alt="" className="size-10 shrink-0 rounded-md object-cover" />
        )
      ) : (
        <span className="bg-info text-ink flex size-10 shrink-0 items-center justify-center rounded-md">
          <FileText className="size-5" aria-hidden />
        </span>
      )}
      <span className="min-w-0">
        <span className="block truncate text-xs font-semibold max-md:text-sm">{upload.file.name}</span>
        <span
          className={cn("text-[0.6875rem]", upload.status === "failed" ? "text-pink-soft" : "text-faint-foreground")}
        >
          {upload.status === "uploading"
            ? "Uploading…"
            : upload.status === "failed"
              ? "Upload failed"
              : formatSize(upload.file.size)}
        </span>
      </span>
      {upload.status === "uploading" && (
        <Loader2
          className="text-primary absolute top-2 right-2 size-4 animate-spin max-md:top-1/2 max-md:right-3.5 max-md:-mt-2"
          aria-hidden
        />
      )}
      {upload.status !== "uploading" && (
        <button
          type="button"
          aria-label={`Remove ${upload.file.name}`}
          onClick={onRemove}
          className="text-label-foreground hover:text-foreground absolute top-1.5 right-1.5 max-md:inset-y-0 max-md:right-0 max-md:flex max-md:w-11 max-md:items-center max-md:justify-center"
        >
          <X className="size-4" />
        </button>
      )}
    </div>
  );
}

/**
 * Writes and sends a message: Enter sends, Shift+Enter breaks the line; on a phone Enter breaks the line
 * and only the button sends. `+` attaches up to 10 files (25 MB each),
 * uploaded as soon as they are picked. Announces typing and shows who else is typing.
 */
export function Composer({
  channelId,
  channelName,
  replyTo,
  onCancelReply,
  onSend,
  onEditLast,
  inputRef,
}: {
  channelId: string;
  channelName: string;
  replyTo: Message | undefined;
  onCancelReply: () => void;
  onSend: (input: SendInput) => void;
  /** Arrow up in an empty composer: edit the viewer's newest message; false when there is none. */
  onEditLast: () => boolean;
  inputRef?: RefObject<HTMLTextAreaElement | null>;
}) {
  const [text, setText] = useState("");
  const [uploads, setUploads] = useState<Upload[]>([]);
  const [notice, setNotice] = useState<string | undefined>();
  const ownInput = useRef<HTMLTextAreaElement>(null);
  const input = inputRef ?? ownInput;
  const phone = useIsPhone();
  const picker = useRef<HTMLInputElement>(null);
  const announcer = useTypingAnnouncer(channelId);
  const replyName = useDisplayName(replyTo?.authorId);

  useEffect(() => {
    if (replyTo) input.current?.focus();
  }, [replyTo, input]);

  // free the image previews when the composer goes away
  const previews = useRef(new Set<string>());
  useEffect(() => {
    const urls = previews.current;
    return () => urls.forEach((url) => URL.revokeObjectURL(url));
  }, []);

  const uploading = uploads.some((u) => u.status === "uploading");
  const ready = uploads.filter((u) => u.status === "done" && u.attachment).map((u) => u.attachment!);
  const canSend = !uploading && (text.trim().length > 0 || ready.length > 0);

  const send = () => {
    if (!canSend) return;
    onSend({ content: text.trim(), replyTo: replyTo?.id, attachments: ready, nonce: newNonce() });
    setText("");
    setUploads([]);
    setNotice(undefined);
    onCancelReply();
    announcer.sent();
  };

  const onKeyDown = (e: KeyboardEvent<HTMLTextAreaElement>) => {
    if (e.key === "Enter" && !phone && !e.shiftKey && !e.nativeEvent.isComposing) {
      e.preventDefault();
      send();
    } else if (e.key === "Escape" && replyTo) {
      onCancelReply();
    } else if (
      e.key === "ArrowUp" &&
      !e.shiftKey &&
      !e.altKey &&
      !e.ctrlKey &&
      !e.metaKey &&
      !text &&
      uploads.length === 0 &&
      onEditLast()
    ) {
      e.preventDefault();
    }
  };

  const onChange = (e: ChangeEvent<HTMLTextAreaElement>) => {
    setText(e.target.value);
    if (e.target.value.trim()) announcer.typing();
  };

  const pick = (e: ChangeEvent<HTMLInputElement>) => {
    const files = [...(e.target.files ?? [])];
    e.target.value = "";
    const room = MAX_FILES - uploads.length;
    const accepted = files.filter((f) => f.size <= MAX_BYTES).slice(0, Math.max(0, room));
    setNotice(
      files.length > accepted.length
        ? `Up to ${MAX_FILES} files per message, 25 MB each; ${files.length - accepted.length} skipped.`
        : undefined,
    );
    for (const file of accepted) {
      const key = newNonce();
      const kind = mediaKind(file.type);
      const preview = kind === "image" || kind === "video" ? URL.createObjectURL(file) : undefined;
      if (preview) previews.current.add(preview);
      setUploads((list) => [...list, { key, file, preview, status: "uploading" }]);
      const settle = (patch: Partial<Upload>) =>
        setUploads((list) => list.map((u) => (u.key === key ? { ...u, ...patch } : u)));
      uploadAttachment(channelId, file).then(
        (attachment) => settle({ status: "done", attachment }),
        () => settle({ status: "failed" }),
      );
    }
  };

  return (
    <div className="relative shrink-0 px-5 pb-6 max-md:px-2.5 max-md:pb-4">
      {/* floats over the end of the messages, so the field never moves; see-through, and clicks pass to what is behind */}
      <div className="pointer-events-none absolute inset-x-5 bottom-full mb-0.5 flex gap-3 text-xs max-md:inset-x-3.5 max-md:mb-1 max-md:flex-wrap-reverse max-md:gap-1">
        <div className="flex min-w-0" aria-live="polite">
          {notice ? (
            <p className={cn(floatingClass, "text-pink-soft truncate")}>{notice}</p>
          ) : (
            <TypingIndicator channelId={channelId} />
          )}
        </div>
        <JumpToPresent channelId={channelId} />
      </div>
      <div className="bg-secondary border-input focus-within:border-outline-strong flex flex-col rounded-2xl border-[1.5px] max-md:rounded-[1.125rem]">
        {replyTo && (
          <div className="border-input text-muted-foreground flex items-center gap-2 border-b px-3.5 py-2 text-[0.8125rem] max-md:py-1.5 max-md:pr-1.5 max-md:text-sm">
            <span className="min-w-0 flex-1 truncate">
              Replying to <strong className={nameTintFor(replyTo.authorId)}>@{replyName}</strong>
            </span>
            <button
              type="button"
              aria-label="Cancel reply"
              onClick={onCancelReply}
              className="hover:text-foreground max-md:flex max-md:size-11 max-md:items-center max-md:justify-center"
            >
              <X className="size-4" />
            </button>
          </div>
        )}
        {uploads.length > 0 && (
          <div className="border-input flex flex-wrap gap-2 border-b p-2.5 max-md:max-h-44 max-md:overflow-y-auto">
            {uploads.map((upload) => (
              <UploadChip
                key={upload.key}
                upload={upload}
                onRemove={() => setUploads((list) => list.filter((u) => u.key !== upload.key))}
              />
            ))}
          </div>
        )}
        <div className="flex items-end gap-2 p-1.5 pl-2 max-md:gap-1.5 max-md:p-1.25">
          <Button
            variant="secondary"
            size="icon"
            className="rounded-md max-md:size-11 max-md:rounded-xl"
            aria-label="Attach files"
            disabled={uploads.length >= MAX_FILES}
            onClick={() => picker.current?.click()}
          >
            <Plus className="size-4.5 max-md:size-5" strokeWidth={2.4} />
          </Button>
          <input ref={picker} type="file" multiple hidden onChange={pick} />
          <textarea
            ref={input}
            rows={1}
            value={text}
            maxLength={MAX_LENGTH}
            onChange={onChange}
            onKeyDown={onKeyDown}
            placeholder={`Message #${channelName}`}
            aria-label={`Message #${channelName}`}
            className="placeholder:text-faint-foreground field-sizing-content max-h-[40vh] min-h-9 min-w-0 flex-1 resize-none bg-transparent py-1.5 leading-6 outline-none max-md:px-1 max-md:py-2.5 max-md:text-base max-md:leading-6"
          />
          <Button
            size="sm"
            className="h-9 rounded-md px-3.5 shadow-none max-md:size-11 max-md:rounded-xl max-md:p-0"
            disabled={!canSend}
            // the field keeps the focus, or a phone's keyboard would go away with every message
            onMouseDown={(e) => phone && e.preventDefault()}
            onClick={send}
          >
            <SendHorizontal className="size-4 max-md:size-5" strokeWidth={2.4} />
            <span className="max-md:sr-only">Send</span>
          </Button>
        </div>
      </div>
    </div>
  );
}
