import { FileText, Music, X } from "lucide-react";
import type { Attachment } from "../cache";
import { attachmentUrl, formatSize, mediaKind, parseContent } from "../lib";

/** Message text with ``` blocks, `inline code` and links; everything else stays plain text. */
export function MessageText({ content }: { content: string }) {
  return (
    <div className="text-message leading-normal break-words whitespace-pre-wrap has-[pre]:w-full">
      {parseContent(content).map((segment, index) => {
        switch (segment.kind) {
          case "block":
            return (
              <pre
                key={index}
                className="bg-popover border-border text-primary my-1 overflow-x-auto rounded-xl border px-3.5 py-3 font-mono text-[0.8125rem] leading-relaxed whitespace-pre-wrap"
              >
                {segment.text}
              </pre>
            );
          case "code":
            return (
              <code key={index} className="bg-popover text-primary rounded-sm px-1.5 py-0.5 font-mono text-[0.8125rem]">
                {segment.text}
              </code>
            );
          case "link":
            return (
              <a
                key={index}
                href={segment.text}
                target="_blank"
                rel="noreferrer noopener"
                className="text-info hover:underline"
              >
                {segment.text}
              </a>
            );
          default:
            return <span key={index}>{segment.text}</span>;
        }
      })}
    </div>
  );
}

const MAX_WIDTH = 400;
const MAX_HEIGHT = 300;

/** The box a picture or video is shown in: its own size scaled to fit 400×300, or 400×300 when the size is unknown. */
function fitted(attachment: Attachment) {
  const { width, height } = attachment;
  if (!width || !height) return undefined;
  const scale = Math.min(1, MAX_WIDTH / width, MAX_HEIGHT / height);
  return { width: Math.round(width * scale), height: Math.round(height * scale) };
}

function FileCard({ attachment, url, icon }: { attachment: Attachment; url?: string; icon?: "audio" }) {
  const Icon = icon === "audio" ? Music : FileText;
  return (
    <span className="flex min-w-0 items-center gap-3">
      <span className="bg-info text-ink flex size-9 shrink-0 items-center justify-center rounded-md">
        <Icon className="size-5" aria-hidden />
      </span>
      <span className="min-w-0 flex-1">
        {url ? (
          <a
            href={url}
            target="_blank"
            rel="noreferrer noopener"
            download={attachment.fileName}
            className="text-info block truncate text-sm font-semibold hover:underline"
          >
            {attachment.fileName}
          </a>
        ) : (
          <span className="block truncate text-sm font-semibold">{attachment.fileName}</span>
        )}
        <span className="text-faint-foreground text-xs">{formatSize(attachment.size)}</span>
      </span>
    </span>
  );
}

/** Pictures and videos inline (scaled to fit 400×300), audio with a player, other files as a card with a link. */
function AttachmentView({ channelId, attachment }: { channelId: string; attachment: Attachment }) {
  const url = attachmentUrl(channelId, attachment);
  const kind = url ? mediaKind(attachment.contentType) : undefined;
  const size = fitted(attachment);
  const box = "bg-muted border-border rounded-xl border";

  if (url && kind === "image") {
    return (
      <a key={attachment.id} href={url} target="_blank" rel="noreferrer noopener">
        <img
          src={url}
          alt={attachment.fileName ?? ""}
          width={size?.width}
          height={size?.height}
          loading="lazy"
          className={`${box} max-h-[300px] max-w-[400px] object-contain`}
        />
      </a>
    );
  }
  if (url && kind === "video") {
    return (
      <video
        key={attachment.id}
        src={url}
        controls
        preload="metadata"
        width={size?.width}
        height={size?.height}
        aria-label={attachment.fileName}
        className={`${box} max-h-[300px] max-w-[400px]`}
      />
    );
  }
  if (url && kind === "audio") {
    return (
      <div key={attachment.id} className={`${box} flex w-80 flex-col gap-2.5 px-3.5 py-3`}>
        <FileCard attachment={attachment} url={url} icon="audio" />
        <audio src={url} controls preload="metadata" className="h-9 w-full" />
      </div>
    );
  }
  return (
    <div key={attachment.id} className={`${box} w-72 px-3.5 py-3`}>
      <FileCard attachment={attachment} url={url} />
    </div>
  );
}

/** A message's attachments; with `onRemove` (while editing) each gets a remove button. */
export function Attachments({
  channelId,
  attachments,
  onRemove,
}: {
  channelId: string;
  attachments: Attachment[];
  onRemove?: (attachment: Attachment) => void;
}) {
  if (attachments.length === 0) return null;
  return (
    <div className="mt-1 flex flex-wrap items-start gap-2">
      {attachments.map((attachment) =>
        onRemove ? (
          <div key={attachment.id} className="relative">
            <AttachmentView channelId={channelId} attachment={attachment} />
            <button
              type="button"
              aria-label={`Remove ${attachment.fileName ?? "attachment"}`}
              onClick={() => onRemove(attachment)}
              className="bg-card border-input text-label-foreground hover:text-pink-soft absolute -top-2 -right-2 flex size-6 items-center justify-center rounded-full border"
            >
              <X className="size-3.5" />
            </button>
          </div>
        ) : (
          <AttachmentView key={attachment.id} channelId={channelId} attachment={attachment} />
        ),
      )}
    </div>
  );
}
