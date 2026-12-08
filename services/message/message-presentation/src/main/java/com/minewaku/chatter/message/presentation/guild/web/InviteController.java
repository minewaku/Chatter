package com.minewaku.chatter.message.presentation.guild.web;

import com.minewaku.chatter.message.guild.api.command.CreateInviteUseCase;
import com.minewaku.chatter.message.guild.api.command.JoinByInviteUseCase;
import com.minewaku.chatter.message.guild.api.command.RevokeInviteUseCase;
import com.minewaku.chatter.message.guild.api.query.ListInvitesUseCase;
import com.minewaku.chatter.message.presentation.guild.dto.GuildResponse;
import com.minewaku.chatter.message.presentation.guild.dto.InviteRequest;
import com.minewaku.chatter.message.presentation.guild.dto.InviteResponse;
import com.minewaku.chatter.message.presentation.shared.error.PathIds;
import com.minewaku.chatter.message.presentation.shared.security.AccessPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Invites are the owner's; anyone signed in may join with a code. */
@Tag(name = "Invites")
@RestController
@RequiredArgsConstructor
public class InviteController {

    private static final String GUILD_INVITES = "/api/v1/guilds/{guildId}/invites";

    private final CreateInviteUseCase create;
    private final ListInvitesUseCase list;
    private final RevokeInviteUseCase revoke;
    private final JoinByInviteUseCase join;

    @Operation(summary = "Create an invite", description = "Owner only.")
    @PostMapping(GUILD_INVITES)
    @ResponseStatus(HttpStatus.CREATED)
    public InviteResponse create(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String guildId,
            @RequestBody(required = false) InviteRequest request) {
        InviteRequest body = request == null ? new InviteRequest(null, null) : request;
        var result = create.handle(new CreateInviteUseCase.Command(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(guildId, "guildId"),
                body.maxUses(),
                body.expiresInSeconds()));
        return InviteResponse.from(result.invite());
    }

    @Operation(summary = "List a guild's invites", description = "Owner only.")
    @GetMapping(GUILD_INVITES)
    public List<InviteResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable String guildId) {
        var result = list.handle(new ListInvitesUseCase.Query(
                AccessPrincipal.from(jwt).userId(), PathIds.positive(guildId, "guildId")));
        return result.invites().stream().map(InviteResponse::from).toList();
    }

    @Operation(summary = "Revoke an invite", description = "Owner only.")
    @DeleteMapping("/api/v1/invites/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable String code) {
        revoke.handle(new RevokeInviteUseCase.Command(AccessPrincipal.from(jwt).userId(), code));
    }

    /** 200 with the guild, whether the caller just joined or already was a member. */
    @Operation(summary = "Join a guild with an invite code", description = "200 with the guild, whether the caller just joined or already was a member.")
    @PostMapping("/api/v1/invites/{code}/join")
    public GuildResponse join(@AuthenticationPrincipal Jwt jwt, @PathVariable String code) {
        var result = join.handle(new JoinByInviteUseCase.Command(AccessPrincipal.from(jwt).userId(), code));
        return GuildResponse.from(result.guild());
    }
}
