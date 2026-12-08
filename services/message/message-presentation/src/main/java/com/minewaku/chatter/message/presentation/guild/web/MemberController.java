package com.minewaku.chatter.message.presentation.guild.web;

import com.minewaku.chatter.message.guild.api.command.BanMemberUseCase;
import com.minewaku.chatter.message.guild.api.command.KickMemberUseCase;
import com.minewaku.chatter.message.guild.api.command.LeaveGuildUseCase;
import com.minewaku.chatter.message.guild.api.command.UnbanMemberUseCase;
import com.minewaku.chatter.message.guild.api.query.ListBansUseCase;
import com.minewaku.chatter.message.guild.api.query.ListMembersUseCase;
import com.minewaku.chatter.message.presentation.guild.dto.BanRequest;
import com.minewaku.chatter.message.presentation.guild.dto.BanResponse;
import com.minewaku.chatter.message.presentation.guild.dto.MemberResponse;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Members and bans of a guild. Leaving is anyone's but the owner's; kicking and banning are the owner's. */
@Tag(name = "Members")
@RestController
@RequiredArgsConstructor
public class MemberController {

    private static final String MEMBERS = "/api/v1/guilds/{guildId}/members";
    private static final String BANS = "/api/v1/guilds/{guildId}/bans";

    private final ListMembersUseCase list;
    private final LeaveGuildUseCase leave;
    private final KickMemberUseCase kick;
    private final BanMemberUseCase ban;
    private final UnbanMemberUseCase unban;
    private final ListBansUseCase listBans;

    /** Ordered by user id; page on with {@code after} = the last user id of the previous page. */
    @Operation(summary = "List a guild's members", description = "Ordered by user id; page on with `after` = the last user id of the previous page.")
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

    @Operation(summary = "Leave a guild", description = "Anyone but the owner.")
    @DeleteMapping(MEMBERS + "/@me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@AuthenticationPrincipal Jwt jwt, @PathVariable String guildId) {
        leave.handle(new LeaveGuildUseCase.Command(
                AccessPrincipal.from(jwt).userId(), PathIds.positive(guildId, "guildId")));
    }

    /** 204 also when the user was not a member. */
    @Operation(summary = "Kick a member", description = "Owner only; 204 also when the user was not a member.")
    @DeleteMapping(MEMBERS + "/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void kick(@AuthenticationPrincipal Jwt jwt, @PathVariable String guildId, @PathVariable String userId) {
        kick.handle(new KickMemberUseCase.Command(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(guildId, "guildId"),
                PathIds.positive(userId, "userId")));
    }

    @Operation(summary = "List a guild's bans", description = "Owner only.")
    @GetMapping(BANS)
    public List<BanResponse> bans(@AuthenticationPrincipal Jwt jwt, @PathVariable String guildId) {
        var result = listBans.handle(new ListBansUseCase.Query(
                AccessPrincipal.from(jwt).userId(), PathIds.positive(guildId, "guildId")));
        return result.bans().stream().map(BanResponse::from).toList();
    }

    /** Bans a member or anyone else; the membership, if any, goes in the same step. */
    @Operation(summary = "Ban a user", description = "Owner only; bans a member or anyone else, the membership goes in the same step.")
    @PutMapping(BANS + "/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void ban(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String guildId,
            @PathVariable String userId,
            @RequestBody(required = false) BanRequest request) {
        ban.handle(new BanMemberUseCase.Command(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(guildId, "guildId"),
                PathIds.positive(userId, "userId"),
                request == null ? null : request.reason()));
    }

    /** 204 also when the user was not banned. */
    @Operation(summary = "Lift a ban", description = "Owner only; 204 also when the user was not banned.")
    @DeleteMapping(BANS + "/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unban(@AuthenticationPrincipal Jwt jwt, @PathVariable String guildId, @PathVariable String userId) {
        unban.handle(new UnbanMemberUseCase.Command(
                AccessPrincipal.from(jwt).userId(),
                PathIds.positive(guildId, "guildId"),
                PathIds.positive(userId, "userId")));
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
