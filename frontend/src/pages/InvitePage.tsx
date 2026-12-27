import { X } from "lucide-react";
import { useEffect, useRef } from "react";
import { Link, useNavigate, useParams } from "react-router";
import { paths } from "@/shared/paths";
import { guildErrorMessage, useJoinGuild } from "@/features/guilds";
import { ApiRequestError } from "@/shared/api/errors";
import { Button } from "@/shared/ui/button";

/** /invite/:code joins the guild (already a member is fine) and opens it. */
export function InvitePage() {
  const { code = "" } = useParams();
  const navigate = useNavigate();
  const join = useJoinGuild();
  const started = useRef(false);

  useEffect(() => {
    if (started.current) return;
    started.current = true;
    join.mutate(code, {
      onSuccess: (guild) => {
        const first = guild.channels?.[0]?.id;
        if (guild.id) navigate(first ? paths.channel(guild.id, first) : paths.guild(guild.id), { replace: true });
      },
    });
  }, [code, join, navigate]);

  const error =
    join.error instanceof ApiRequestError && join.error.code === "not_found"
      ? "This invite does not exist."
      : join.error instanceof ApiRequestError && join.error.code === "forbidden"
        ? "You cannot join this guild."
        : guildErrorMessage(join.error);

  return (
    <section className="bg-card border-border shadow-dialog flex w-full max-w-110 flex-col items-center gap-4.5 rounded-[1.75rem] border px-8 pt-9 pb-8 text-center max-md:px-6 max-md:pt-8 max-md:pb-7">
      {join.isError ? (
        <span className="bg-destructive text-ink flex size-18 -rotate-6 items-center justify-center rounded-3xl">
          <X className="size-9" strokeWidth={2.6} aria-hidden />
        </span>
      ) : (
        <span className="bg-muted flex size-18 items-center justify-center rounded-3xl" aria-hidden>
          <span className="border-input border-t-primary size-8.5 animate-spin rounded-full border-4" />
        </span>
      )}
      <h1 className="text-3xl font-bold tracking-tight max-md:text-[1.75rem]">
        {join.isError ? "Could not join" : "Joining…"}
      </h1>
      {!join.isError && (
        <p className="text-muted-foreground md:hidden">
          Invite <code className="text-foreground font-mono">{code}</code>
        </p>
      )}
      {join.isError && (
        <>
          <p className="text-muted-foreground text-ui" role="alert">
            {error}
          </p>
          <Button asChild size="xl" className="w-full">
            <Link to={paths.home}>Go home</Link>
          </Button>
        </>
      )}
    </section>
  );
}
