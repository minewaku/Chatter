import { useEffect, useRef } from "react";
import { Link, useNavigate, useParams } from "react-router";
import { paths } from "@/shared/paths";
import { guildErrorMessage, useJoinGuild } from "@/features/guilds";
import { ApiRequestError } from "@/shared/api/errors";
import { Button } from "@/shared/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/shared/ui/card";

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
    <Card>
      <CardHeader>
        <CardTitle>{join.isError ? "Could not join" : "Joining…"}</CardTitle>
      </CardHeader>
      {join.isError && (
        <CardContent className="grid gap-4">
          <p className="text-muted-foreground text-sm" role="alert">
            {error}
          </p>
          <Button asChild>
            <Link to={paths.home}>Go home</Link>
          </Button>
        </CardContent>
      )}
    </Card>
  );
}
