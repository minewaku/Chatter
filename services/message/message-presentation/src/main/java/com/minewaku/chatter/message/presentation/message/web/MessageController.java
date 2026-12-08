package com.minewaku.chatter.message.presentation.message.web;

import com.minewaku.chatter.message.message.api.command.DeleteMessageUseCase;
import com.minewaku.chatter.message.message.api.command.EditMessageUseCase;
import com.minewaku.chatter.message.message.api.command.SendMessageUseCase;
import com.minewaku.chatter.message.message.api.query.ReadHistoryUseCase;
import com.minewaku.chatter.message.presentation.message.dto.EditMessageRequest;
import com.minewaku.chatter.message.presentation.message.dto.EditMessageResponse;
import com.minewaku.chatter.message.presentation.message.dto.MessageResponse;
import com.minewaku.chatter.message.presentation.message.dto.SendMessageRequest;
import com.minewaku.chatter.message.presentation.message.dto.SendMessageResponse;
import com.minewaku.chatter.message.presentation.shared.error.PathIds;
import com.minewaku.chatter.message.presentation.shared.security.AccessPrincipal;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Reading history and sending, editing and deleting messages, always as the caller (the token's subject). */
@Tag(name = "Messages")
@RestController
@RequiredArgsConstructor
public class MessageController {

    private static final String MESSAGES = "/api/v1/channels/{channelId}/messages";

    private final SendMessageUseCase send;
    private final EditMessageUseCase edit;
    private final DeleteMessageUseCase delete;
    private final ReadHistoryUseCase history;

    /** A page of history, newest first, anchored on at most one of {@code before}, {@code after} or {@code around}. */
    @Operation(summary = "Read a page of channel history", description = "Newest first, anchored on at most one of `before`, `after` or `around`.")
    @GetMapping(MESSAGES)
    public List<MessageResponse> history(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String channelId,
            @RequestParam(required = false) String before,
            @RequestParam(required = false) String after,
            @RequestParam(required = false) String around,
            @RequestParam(required = false) String limit) {
        var result = history.handle(new ReadHistoryUseCase.Query(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(channelId, "channelId"),
                PathIds.positiveOrNull(before, "before"),
                PathIds.positiveOrNull(after, "after"),
                PathIds.positiveOrNull(around, "around"),
                limitOf(limit)));
        return result.messages().stream().map(MessageResponse::from).toList();
    }

    /** 201 for a new message, 200 when the nonce shows it was already sent. */
    @Operation(summary = "Send a message", description = "201 for a new message, 200 when the nonce shows it was already sent.")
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

    @Operation(summary = "Edit a message")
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
    @Operation(summary = "Delete a message", description = "204 whether or not the message still existed.")
    @DeleteMapping(MESSAGES + "/{messageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal Jwt jwt, @PathVariable String channelId, @PathVariable String messageId) {
        delete.handle(new DeleteMessageUseCase.Command(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(channelId, "channelId"),
                PathIds.positive(messageId, "messageId")));
    }

    /** Null when absent; the range itself is checked by the use case. */
    private static Integer limitOf(String text) {
        if (text == null) {
            return null;
        }
        try {
            return Integer.valueOf(text);
        } catch (NumberFormatException e) {
            throw new InvalidValueException("limit", "history_limit", "The limit must be 1 to 100.");
        }
    }
}
