package com.minewaku.chatter.message.presentation.message.web;

import com.minewaku.chatter.message.message.api.command.StartTypingUseCase;
import com.minewaku.chatter.message.presentation.shared.error.PathIds;
import com.minewaku.chatter.message.presentation.shared.security.AccessPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The caller is typing in a channel: the members of its guild receive {@code TYPING_START}. A client calls it when the
 * user starts typing and again every few seconds while they go on; 204 whether or not this call was announced.
 */
@RestController
@RequiredArgsConstructor
public class TypingController {

    private final StartTypingUseCase typing;

    @PostMapping("/api/v1/channels/{channelId}/typing")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void startTyping(@AuthenticationPrincipal Jwt jwt, @PathVariable String channelId) {
        typing.handle(new StartTypingUseCase.Command(
                AccessPrincipal.from(jwt).userId(), PathIds.positive(channelId, "channelId")));
    }
}
