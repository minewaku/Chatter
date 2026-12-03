package com.minewaku.chatter.message.presentation.message.web;

import com.minewaku.chatter.message.message.api.command.DeleteMessageUseCase;
import com.minewaku.chatter.message.message.api.command.EditMessageUseCase;
import com.minewaku.chatter.message.message.api.command.SendMessageUseCase;
import com.minewaku.chatter.message.presentation.message.dto.EditMessageRequest;
import com.minewaku.chatter.message.presentation.message.dto.EditMessageResponse;
import com.minewaku.chatter.message.presentation.message.dto.SendMessageRequest;
import com.minewaku.chatter.message.presentation.message.dto.SendMessageResponse;
import com.minewaku.chatter.message.presentation.shared.error.PathIds;
import com.minewaku.chatter.message.presentation.shared.security.AccessPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Sending, editing and deleting messages, always as the caller (the token's subject). */
@RestController
@RequiredArgsConstructor
public class MessageController {

    private static final String MESSAGES = "/api/v1/channels/{channelId}/messages";

    private final SendMessageUseCase send;
    private final EditMessageUseCase edit;
    private final DeleteMessageUseCase delete;

    /** 201 for a new message, 200 when the nonce shows it was already sent. */
    @PostMapping(MESSAGES)
    public ResponseEntity<SendMessageResponse> send(
            @AuthenticationPrincipal Jwt jwt, @PathVariable String channelId, @RequestBody SendMessageRequest request) {
        var result = send.handle(new SendMessageUseCase.Command(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(channelId, "channelId"),
                request.content(),
                PathIds.positiveOrNull(request.replyTo(), "replyTo"),
                request.attachmentIds(),
                request.nonce()));
        return ResponseEntity.status(result.repeated() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(new SendMessageResponse(Long.toString(result.messageId()), result.repeated()));
    }

    @PatchMapping(MESSAGES + "/{messageId}")
    public EditMessageResponse edit(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String channelId,
            @PathVariable String messageId,
            @RequestBody EditMessageRequest request) {
        var result = edit.handle(new EditMessageUseCase.Command(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(channelId, "channelId"),
                PathIds.positive(messageId, "messageId"),
                request.content(),
                request.keptAttachmentIds()));
        return new EditMessageResponse(result.changed());
    }

    /** 204 whether or not the message still existed. */
    @DeleteMapping(MESSAGES + "/{messageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal Jwt jwt, @PathVariable String channelId, @PathVariable String messageId) {
        delete.handle(new DeleteMessageUseCase.Command(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(channelId, "channelId"),
                PathIds.positive(messageId, "messageId")));
    }
}
