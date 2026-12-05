package com.minewaku.chatter.message.presentation.guild.web;

import com.minewaku.chatter.message.guild.api.query.ListMembersUseCase;
import com.minewaku.chatter.message.presentation.guild.dto.MemberResponse;
import com.minewaku.chatter.message.presentation.shared.error.PathIds;
import com.minewaku.chatter.message.presentation.shared.security.AccessPrincipal;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Members of a guild. */
@RestController
@RequiredArgsConstructor
public class MemberController {

    private static final String MEMBERS = "/api/v1/guilds/{guildId}/members";

    private final ListMembersUseCase list;

    /** Ordered by user id; page on with {@code after} = the last user id of the previous page. */
    @GetMapping(MEMBERS)
    public List<MemberResponse> list(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String guildId,
            @RequestParam(required = false) String after,
            @RequestParam(required = false) String limit) {
        var result = list.handle(new ListMembersUseCase.Query(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(guildId, "guildId"),
                PathIds.positiveOrNull(after, "after"),
                limitOf(limit)));
        return result.members().stream().map(MemberResponse::from).toList();
    }

    private static Integer limitOf(String text) {
        if (text == null) {
            return null;
        }
        try {
            return Integer.valueOf(text);
        } catch (NumberFormatException e) {
            throw new InvalidValueException("limit", "members_limit", "The limit must be 1 to 1000.");
        }
    }
}
