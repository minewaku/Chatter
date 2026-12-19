package com.minewaku.chatter.message.presentation.message.web;

import com.minewaku.chatter.message.message.api.command.AddReactionUseCase;
import com.minewaku.chatter.message.message.api.command.RemoveReactionUseCase;
import com.minewaku.chatter.message.message.api.query.ListReactionUsersUseCase;
import com.minewaku.chatter.message.presentation.message.dto.ReactionUserResponse;
import com.minewaku.chatter.message.presentation.shared.error.PathIds;
import com.minewaku.chatter.message.presentation.shared.security.AccessPrincipal;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reactions to a message. {@code emoji} is one URL-encoded Unicode emoji. Adding and removing are idempotent: 204
 * whether or not anything changed, and members are told only when something did.
 */
@Tag(name = "Reactions")
@RestController
@RequiredArgsConstructor
public class ReactionController {

    private static final String REACTION = "/api/v1/channels/{channelId}/messages/{messageId}/reactions/{emoji}";

    private final AddReactionUseCase add;
    private final RemoveReactionUseCase remove;
    private final ListReactionUsersUseCase users;

    @Operation(summary = "React to a message", description = "`emoji` is one URL-encoded Unicode emoji. 204 also when the caller had already reacted with it. A message carries at most 20 different emoji.")
    @PutMapping(REACTION + "/@me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void add(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String channelId,
            @PathVariable String messageId,
            @PathVariable String emoji) {
        add.handle(new AddReactionUseCase.Command(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(channelId, "channelId"),
                PathIds.positive(messageId, "messageId"),
                emoji));
    }

    @Operation(summary = "Remove the caller's reaction", description = "204 whether or not the caller had reacted with this emoji.")
    @DeleteMapping(REACTION + "/@me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeOwn(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String channelId,
            @PathVariable String messageId,
            @PathVariable String emoji) {
        long caller = AccessPrincipal.from(jwt).userId();
        remove(caller, channelId, messageId, emoji, caller);
    }

    @Operation(summary = "Remove another user's reaction", description = "For the guild's owner. 204 whether or not the user had reacted with this emoji.")
    @DeleteMapping(REACTION + "/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeOf(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String channelId,
            @PathVariable String messageId,
            @PathVariable String emoji,
            @PathVariable String userId) {
        remove(AccessPrincipal.from(jwt).userId(), channelId, messageId, emoji, PathIds.positive(userId, "userId"));
    }

    @Operation(summary = "List who reacted with an emoji", description = "By user id; pass the last one as `after` for the next page. `limit` is 1 to 100, 25 by default.")
    @GetMapping(REACTION)
    public List<ReactionUserResponse> users(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String channelId,
            @PathVariable String messageId,
            @PathVariable String emoji,
            @RequestParam(required = false) String after,
            @RequestParam(required = false) String limit) {
        var result = users.handle(new ListReactionUsersUseCase.Query(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(channelId, "channelId"),
                PathIds.positive(messageId, "messageId"),
                emoji,
                PathIds.positiveOrNull(after, "after"),
                limitOf(limit)));
        return result.userIds().stream()
                .map(id -> new ReactionUserResponse(Long.toString(id)))
                .toList();
    }

    private void remove(long caller, String channelId, String messageId, String emoji, long reactor) {
        remove.handle(new RemoveReactionUseCase.Command(
                caller,
                PathIds.positive(channelId, "channelId"),
                PathIds.positive(messageId, "messageId"),
                emoji,
                reactor));
    }

    /** Null when absent; the range itself is checked by the use case. */
    private static Integer limitOf(String text) {
        if (text == null) {
            return null;
        }
        try {
            return Integer.valueOf(text);
        } catch (NumberFormatException e) {
            throw new InvalidValueException("limit", "reaction_users_limit", "The limit must be 1 to 100.");
        }
    }
}
