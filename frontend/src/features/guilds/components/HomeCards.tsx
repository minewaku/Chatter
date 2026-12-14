import { Plus } from "lucide-react";
import { type FormEvent, useState } from "react";
import { Link } from "react-router";
import { useGuildPresence, useOnlineMap } from "@/features/realtime";
import { useSession } from "@/shared/api/session";
import { paths } from "@/shared/paths";
import { type Guild, useJoinGuild, useMembers } from "../api";
import { inviteCodeFrom, joinErrorMessage } from "../lib";
import { useOpenGuild } from "../useOpenGuild";
import { AddGuildDialog } from "./AddGuildDialog";
import { GuildIcon } from "./GuildIcon";

/** The lime "Create a guild" card; opens the add-guild dialog. */
export function CreateGuildCard() {
  const [open, setOpen] = useState(false);
  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        className="bg-primary text-ink flex flex-col gap-3.5 rounded-[1.375rem] p-6 text-left transition hover:brightness-105"
      >
        <span className="bg-ink text-primary flex size-11 items-center justify-center rounded-[0.875rem]">
          <Plus className="size-5.5" strokeWidth={2.6} aria-hidden />
        </span>
        <span className="font-display text-[1.375rem] font-bold">Create a guild</span>
        <span className="text-sm leading-snug">
          Start a space for your team, club or friends. You&apos;ll get a #general channel to begin with.
        </span>
      </button>
      <AddGuildDialog open={open} onOpenChange={setOpen} />
    </>
  );
}

/** The pink "Got an invite?" card: paste a code or link and join. */
export function JoinInviteCard() {
  const [value, setValue] = useState("");
  const join = useJoinGuild();
  const open = useOpenGuild();
  const submit = (e: FormEvent) => {
    e.preventDefault();
    const code = inviteCodeFrom(value);
    if (code) join.mutate(code, { onSuccess: open });
  };
  return (
    <form onSubmit={submit} noValidate className="bg-destructive text-ink flex flex-col gap-3.5 rounded-[1.375rem] p-6">
      <span className="font-display text-[1.375rem] font-bold">Got an invite?</span>
      <label className="flex flex-col gap-1.5 text-[0.8125rem] font-semibold">
        Paste the link or code
        <span className="flex gap-2">
          <input
            value={value}
            onChange={(e) => setValue(e.target.value)}
            autoComplete="off"
            placeholder="e.g. hTKzmak"
            className="bg-ink text-foreground placeholder:text-faint-foreground h-11 min-w-0 flex-1 rounded-xl px-3.5 text-sm font-normal outline-none focus-visible:ring-2 focus-visible:ring-white/60"
          />
          <button
            type="submit"
            disabled={join.isPending || !value.trim()}
            className="bg-ink h-11 rounded-xl px-4.5 font-bold text-white disabled:opacity-60"
          >
            {join.isPending ? "Joining…" : "Join"}
          </button>
        </span>
      </label>
      {join.isError && (
        <p role="alert" className="text-[0.8125rem] font-semibold">
          {joinErrorMessage(join.error)}
        </p>
      )}
    </form>
  );
}

/** One guild on the home page: icon, name, the user's role, member count and who is online. */
export function GuildCard({ guild }: { guild: Guild }) {
  const guildId = guild.id ?? "";
  const self = useSession((s) => s.userId);
  const members = useMembers(guildId).data;
  useGuildPresence(guildId);
  const online = useOnlineMap();
  const onlineCount = members?.filter((m) => m.userId && (online[m.userId] || m.userId === self)).length ?? 0;
  const role = guild.ownerId === self ? "Owner" : "Member";
  const count = members ? `${members.length} ${members.length === 1 ? "member" : "members"}` : "…";
  const first = guild.channels?.[0]?.id;

  return (
    <Link
      to={first ? paths.channel(guildId, first) : paths.guild(guildId)}
      aria-label={guild.name}
      className="bg-surface-main border-border hover:border-input flex flex-col gap-4 rounded-[1.25rem] border p-5 transition"
    >
      <span className="flex items-center justify-between">
        <span className="rounded-squircle size-13 overflow-hidden">
          <GuildIcon guild={guild} className="text-lg" />
        </span>
        {onlineCount > 0 && (
          <span className="text-label-foreground flex items-center gap-1.5 text-xs font-semibold">
            <span className="bg-online size-2 rounded-full" aria-hidden />
            {onlineCount} online
          </span>
        )}
      </span>
      <span className="flex flex-col gap-1">
        <strong className="font-display truncate text-lg">{guild.name}</strong>
        <span className="text-muted-foreground text-[0.8125rem]">
          {role} · {count}
        </span>
      </span>
    </Link>
  );
}
