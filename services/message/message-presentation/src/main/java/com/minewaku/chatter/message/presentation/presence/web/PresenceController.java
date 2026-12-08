package com.minewaku.chatter.message.presentation.presence.web;

import com.minewaku.chatter.message.message.api.query.ListOnlineMembersUseCase;
import com.minewaku.chatter.message.presentation.presence.dto.PresenceResponse;
import com.minewaku.chatter.message.presentation.shared.error.PathIds;
import com.minewaku.chatter.message.presentation.shared.security.AccessPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * The online members of a guild, read when a client opens it; later changes arrive as {@code PRESENCE_UPDATE}. A member
 * not listed is offline. Members only.
 */
@Tag(name = "Presence")
@RestController
@RequiredArgsConstructor
public class PresenceController {

    private final ListOnlineMembersUseCase onlineMembers;

    @Operation(summary = "List the online members of a guild", description = "Members only. A member not listed is offline; later changes arrive as PRESENCE_UPDATE.")
    @GetMapping("/api/v1/guilds/{guildId}/presences")
    public List<PresenceResponse> presences(@AuthenticationPrincipal Jwt jwt, @PathVariable String guildId) {
        var result = onlineMembers.handle(new ListOnlineMembersUseCase.Query(
                AccessPrincipal.from(jwt).userId(), PathIds.positive(guildId, "guildId")));
        return result.onlineUserIds().stream().map(PresenceResponse::online).toList();
    }
}
