package com.minewaku.chatter.message.presentation.guild.web;

import com.minewaku.chatter.message.guild.api.command.CommitGuildIconUseCase;
import com.minewaku.chatter.message.guild.api.command.RemoveGuildIconUseCase;
import com.minewaku.chatter.message.guild.api.command.RequestGuildIconUploadUseCase;
import com.minewaku.chatter.message.presentation.guild.dto.GuildResponse;
import com.minewaku.chatter.message.presentation.guild.dto.IconCommitRequest;
import com.minewaku.chatter.message.presentation.guild.dto.IconUploadRequest;
import com.minewaku.chatter.message.presentation.guild.dto.IconUploadResponse;
import com.minewaku.chatter.message.presentation.shared.error.PathIds;
import com.minewaku.chatter.message.presentation.shared.security.AccessPrincipal;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The guild icon (research R18), the owner's: ask for a ticket, upload straight to storage, commit. The icon is served
 * at {@code {public storage URL}/guilds/{guildId}/icon/{iconId}}, which the client builds.
 */
@Tag(name = "Guild icon")
@RestController
@RequiredArgsConstructor
public class GuildIconController {

    private static final String ICON = "/api/v1/guilds/{guildId}/icon";

    private final RequestGuildIconUploadUseCase request;
    private final CommitGuildIconUseCase commit;
    private final RemoveGuildIconUseCase remove;

    @Operation(summary = "Get an upload ticket for the guild icon", description = "Owner only. The icon is served at {public storage URL}/guilds/{guildId}/icon/{iconId}, which the client builds.")
    @PostMapping(ICON + "/upload")
    public IconUploadResponse upload(
            @AuthenticationPrincipal Jwt jwt, @PathVariable String guildId, @RequestBody IconUploadRequest body) {
        if (body.size() == null) {
            throw new InvalidValueException("size", "icon_size", "The size of the file is required.");
        }
        var result = request.handle(new RequestGuildIconUploadUseCase.Command(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(guildId, "guildId"),
                body.contentType(),
                body.size()));
        return new IconUploadResponse(
                result.imageId(), result.uploadUrl(), result.method(), result.headers(), result.fields(),
                result.expiresAt());
    }

    /** 200 with the guild, also when this upload already is the icon. */
    @Operation(summary = "Make an uploaded image the guild icon", description = "200 with the guild, also when this upload already is the icon.")
    @PostMapping(ICON + "/commit")
    public GuildResponse commit(
            @AuthenticationPrincipal Jwt jwt, @PathVariable String guildId, @RequestBody IconCommitRequest body) {
        var result = commit.handle(new CommitGuildIconUseCase.Command(
                AccessPrincipal.from(jwt).userId(), PathIds.positive(guildId, "guildId"), body.imageId()));
        return GuildResponse.from(result.guild());
    }

    /** 204 also when there was no icon. */
    @Operation(summary = "Remove the guild icon", description = "204 also when there was no icon.")
    @DeleteMapping(ICON)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable String guildId) {
        remove.handle(new RemoveGuildIconUseCase.Command(
                AccessPrincipal.from(jwt).userId(), PathIds.positive(guildId, "guildId")));
    }
}
