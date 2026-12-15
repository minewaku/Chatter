import type { Attachment, Message } from "./cache";

/** The DOM id of a message row, so a reply can scroll to its original. */
export const messageElementId = (messageId: string) => `message-${messageId}`;

const storage = import.meta.env.VITE_STORAGE_PUBLIC_URL?.replace(/\/+$/, "");
if (import.meta.env.DEV && !storage) {
  console.warn("VITE_STORAGE_PUBLIC_URL is not set: attachments show as file cards and guild icons as initials.");
}

/** Where an attachment can be read; undefined without `VITE_STORAGE_PUBLIC_URL`. Same bucket as guild icons. */
export function attachmentUrl(channelId: string | undefined, attachment: Attachment): string | undefined {
  if (!storage || !channelId || !attachment.id) return undefined;
  return `${storage}/messages/${channelId}/${attachment.id}`;
}

export type MediaKind = "image" | "video" | "audio";

/** Which inline player a content type gets: only formats browsers play themselves; anything else is a file card. */
export function mediaKind(contentType: string | undefined): MediaKind | undefined {
  const type = (contentType ?? "").toLowerCase().split(";")[0]?.trim() ?? "";
  if (/^image\/(png|jpe?g|gif|webp|avif|bmp|svg\+xml)$/.test(type)) return "image";
  if (/^video\/(mp4|webm|ogg|quicktime)$/.test(type)) return "video";
  if (/^audio\/(mpeg|mp3|mp4|x-m4a|aac|ogg|opus|wav|x-wav|wave|webm|flac|x-flac)$/.test(type)) return "audio";
  return undefined;
}

export function formatSize(bytes: number | undefined): string {
  if (bytes === undefined) return "";
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(0)} KB`;
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`;
}

export function formatTime(iso: string | undefined): string {
  return iso ? new Date(iso).toLocaleTimeString([], { hour: "numeric", minute: "2-digit" }) : "";
}

/** "TODAY", "YESTERDAY" or the date, for the divider between days. */
export function formatDay(iso: string | undefined): string {
  if (!iso) return "";
  const day = new Date(iso);
  const today = new Date();
  const yesterday = new Date(today);
  yesterday.setDate(today.getDate() - 1);
  if (day.toDateString() === today.toDateString()) return "Today";
  if (day.toDateString() === yesterday.toDateString()) return "Yesterday";
  return day.toLocaleDateString([], { weekday: "long", month: "long", day: "numeric", year: "numeric" });
}

const GROUP_WINDOW = 7 * 60_000;

/** One row of the message list: a day divider, or a message that may continue the previous author's group. */
export type Row =
  { kind: "day"; key: string; label: string } | { kind: "message"; key: string; message: Message; continued: boolean };

/** Oldest-first rows with day dividers; a message within 7 minutes of the same author's previous one is "continued". */
export function toRows(oldestFirst: Message[]): Row[] {
  const rows: Row[] = [];
  let previous: Message | undefined;
  for (const message of oldestFirst) {
    const day = new Date(message.createdAt ?? 0).toDateString();
    const newDay = !previous || new Date(previous.createdAt ?? 0).toDateString() !== day;
    if (newDay) rows.push({ kind: "day", key: `day-${day}`, label: formatDay(message.createdAt) });
    const continued =
      !newDay &&
      !!previous &&
      previous.authorId === message.authorId &&
      !message.replyTo &&
      new Date(message.createdAt ?? 0).getTime() - new Date(previous.createdAt ?? 0).getTime() < GROUP_WINDOW;
    rows.push({ kind: "message", key: message.id ?? `nonce-${message.nonce}`, message, continued });
    previous = message;
  }
  return rows;
}

/** Pieces of message text: fenced code blocks, inline code, links and plain text. */
export type Segment =
  | { kind: "text"; text: string }
  | { kind: "code"; text: string }
  | { kind: "block"; text: string }
  | { kind: "link"; text: string };

export function parseContent(content: string): Segment[] {
  const segments: Segment[] = [];
  const blocks = content.split(/```(?:[\w-]*\n)?([\s\S]*?)```/g);
  blocks.forEach((part, index) => {
    if (index % 2 === 1) {
      segments.push({ kind: "block", text: part.replace(/\n$/, "") });
      return;
    }
    for (const [i, piece] of part.split(/`([^`\n]+)`/g).entries()) {
      if (i % 2 === 1) {
        segments.push({ kind: "code", text: piece });
        continue;
      }
      for (const [j, bit] of piece.split(/(https?:\/\/[^\s<]+[^\s<.,;:!?)\]'"])/g).entries()) {
        if (bit) segments.push(j % 2 === 1 ? { kind: "link", text: bit } : { kind: "text", text: bit });
      }
    }
  });
  return segments;
}
