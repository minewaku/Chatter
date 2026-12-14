import { FileText } from "lucide-react";
import type { Attachment } from "../cache";
import { attachmentUrl, formatSize, isImage, parseContent } from "../lib";

/** Message text with ``` blocks, `inline code` and links; everything else stays plain text. */
export function MessageText({ content }: { content: string }) {
  return (
    <div className="text-message leading-normal break-words whitespace-pre-wrap">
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

/** Images inline (scaled to fit 400×300), other files as a card with a download link. */
export function Attachments({ channelId, attachments }: { channelId: string; attachments: Attachment[] }) {
  if (attachments.length === 0) return null;
  return (
    <div className="mt-1 flex flex-wrap gap-2">
      {attachments.map((attachment) => {
        const url = attachmentUrl(channelId, attachment);
        if (url && isImage(attachment)) {
          const { width = 400, height = 300 } = attachment;
          const scale = Math.min(1, 400 / width, 300 / height);
          return (
            <a key={attachment.id} href={url} target="_blank" rel="noreferrer noopener">
              <img
                src={url}
                alt={attachment.fileName ?? ""}
                width={Math.round(width * scale)}
                height={Math.round(height * scale)}
                loading="lazy"
                className="bg-muted border-border rounded-xl border object-cover"
              />
            </a>
          );
        }
        return (
          <div
            key={attachment.id}
            className="bg-muted border-border flex w-72 items-center gap-3 rounded-xl border px-3.5 py-3"
          >
            <span className="bg-info text-ink flex size-9 shrink-0 items-center justify-center rounded-md">
              <FileText className="size-5" aria-hidden />
            </span>
            <span className="min-w-0 flex-1">
              {url ? (
                <a
                  href={url}
                  target="_blank"
                  rel="noreferrer noopener"
                  className="text-info block truncate text-sm font-semibold hover:underline"
                >
                  {attachment.fileName}
                </a>
              ) : (
                <span className="block truncate text-sm font-semibold">{attachment.fileName}</span>
              )}
              <span className="text-faint-foreground text-xs">{formatSize(attachment.size)}</span>
            </span>
          </div>
        );
      })}
    </div>
  );
}
