package com.minewaku.chatter.message.presentation.guild.web;

import com.minewaku.chatter.message.guild.api.command.CreateChannelUseCase;
import com.minewaku.chatter.message.guild.api.command.DeleteChannelUseCase;
import com.minewaku.chatter.message.guild.api.command.UpdateChannelUseCase;
import com.minewaku.chatter.message.presentation.guild.dto.ChannelRequest;
import com.minewaku.chatter.message.presentation.guild.dto.ChannelResponse;
import com.minewaku.chatter.message.presentation.shared.error.PathIds;
import com.minewaku.chatter.message.presentation.shared.security.AccessPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Channels of a guild; every change is the owner's. Messages of a channel are in {@code MessageController}. */
@Tag(name = "Channels")
@RestController
@RequiredArgsConstructor
public class ChannelController {

    private static final String CHANNEL = "/api/v1/channels/{channelId}";

    private final CreateChannelUseCase create;
    private final UpdateChannelUseCase update;
    private final DeleteChannelUseCase delete;

    @Operation(summary = "Create a channel", description = "Owner only.")
    @PostMapping("/api/v1/guilds/{guildId}/channels")
    @ResponseStatus(HttpStatus.CREATED)
    public ChannelResponse create(
            @AuthenticationPrincipal Jwt jwt, @PathVariable String guildId, @RequestBody ChannelRequest request) {
        var result = create.handle(new CreateChannelUseCase.Command(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(guildId, "guildId"),
                request.name(),
                request.topic()));
        return ChannelResponse.from(result.channel());
    }

    @Operation(summary = "Update a channel", description = "Owner only.")
    @PatchMapping(CHANNEL)
    public ChannelResponse update(
            @AuthenticationPrincipal Jwt jwt, @PathVariable String channelId, @RequestBody ChannelRequest request) {
        var result = update.handle(new UpdateChannelUseCase.Command(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(channelId, "channelId"),
                request.name(),
                request.topic()));
        return ChannelResponse.from(result.channel());
    }

    @Operation(summary = "Delete a channel", description = "Owner only.")
    @DeleteMapping(CHANNEL)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String channelId) {
        delete.handle(new DeleteChannelUseCase.Command(
                AccessPrincipal.from(jwt).userId(), PathIds.positive(channelId, "channelId")));
    }
}
