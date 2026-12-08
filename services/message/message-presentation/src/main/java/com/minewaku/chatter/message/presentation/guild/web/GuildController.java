package com.minewaku.chatter.message.presentation.guild.web;

import com.minewaku.chatter.message.guild.api.command.CreateGuildUseCase;
import com.minewaku.chatter.message.guild.api.command.DeleteGuildUseCase;
import com.minewaku.chatter.message.guild.api.command.TransferOwnershipUseCase;
import com.minewaku.chatter.message.guild.api.command.UpdateGuildUseCase;
import com.minewaku.chatter.message.guild.api.query.GetGuildUseCase;
import com.minewaku.chatter.message.guild.api.query.ListMyGuildsUseCase;
import com.minewaku.chatter.message.presentation.guild.dto.GuildRequest;
import com.minewaku.chatter.message.presentation.guild.dto.GuildResponse;
import com.minewaku.chatter.message.presentation.guild.dto.TransferOwnershipRequest;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Guilds, always as the caller (the token's subject). Who may call what: spec 015 research R14. */
@Tag(name = "Guilds")
@RestController
@RequiredArgsConstructor
public class GuildController {

    private static final String GUILDS = "/api/v1/guilds";
    private static final String GUILD = GUILDS + "/{guildId}";

    private final CreateGuildUseCase create;
    private final UpdateGuildUseCase update;
    private final DeleteGuildUseCase delete;
    private final GetGuildUseCase get;
    private final ListMyGuildsUseCase listMine;
    private final TransferOwnershipUseCase transfer;

    @Operation(summary = "Create a guild")
    @PostMapping(GUILDS)
    @ResponseStatus(HttpStatus.CREATED)
    public GuildResponse create(@AuthenticationPrincipal Jwt jwt, @RequestBody GuildRequest request) {
        var result = create.handle(
                new CreateGuildUseCase.Command(AccessPrincipal.from(jwt).userId(), request.name(), request.description()));
        return GuildResponse.from(result.guild());
    }

    @Operation(summary = "List the guilds the caller is a member of")
    @GetMapping(GUILDS)
    public List<GuildResponse> listMine(@AuthenticationPrincipal Jwt jwt) {
        var result = listMine.handle(new ListMyGuildsUseCase.Query(AccessPrincipal.from(jwt).userId()));
        return result.guilds().stream().map(GuildResponse::from).toList();
    }

    @Operation(summary = "Read a guild")
    @GetMapping(GUILD)
    public GuildResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable String guildId) {
        var result = get.handle(new GetGuildUseCase.Query(
                AccessPrincipal.from(jwt).userId(), PathIds.positive(guildId, "guildId")));
        return GuildResponse.from(result.guild());
    }

    @Operation(summary = "Update a guild", description = "Owner only.")
    @PatchMapping(GUILD)
    public GuildResponse update(
            @AuthenticationPrincipal Jwt jwt, @PathVariable String guildId, @RequestBody GuildRequest request) {
        var result = update.handle(new UpdateGuildUseCase.Command(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(guildId, "guildId"),
                request.name(),
                request.description()));
        return GuildResponse.from(result.guild());
    }

    @Operation(summary = "Delete a guild", description = "Owner only.")
    @DeleteMapping(GUILD)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String guildId) {
        delete.handle(new DeleteGuildUseCase.Command(
                AccessPrincipal.from(jwt).userId(), PathIds.positive(guildId, "guildId")));
    }

    /** The new owner must be a member; the old owner stays a member and may then leave. */
    @Operation(summary = "Transfer guild ownership", description = "The new owner must be a member; the old owner stays a member and may then leave.")
    @PutMapping(GUILD + "/owner")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void transfer(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String guildId,
            @RequestBody TransferOwnershipRequest request) {
        transfer.handle(new TransferOwnershipUseCase.Command(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(guildId, "guildId"),
                PathIds.positive(request.userId(), "userId")));
    }
}
