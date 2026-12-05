package com.minewaku.chatter.message.presentation.guild.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minewaku.chatter.message.guild.api.command.BanMemberUseCase;
import com.minewaku.chatter.message.guild.api.command.CreateChannelUseCase;
import com.minewaku.chatter.message.guild.api.command.CreateGuildUseCase;
import com.minewaku.chatter.message.guild.api.command.CreateInviteUseCase;
import com.minewaku.chatter.message.guild.api.command.DeleteChannelUseCase;
import com.minewaku.chatter.message.guild.api.command.DeleteGuildUseCase;
import com.minewaku.chatter.message.guild.api.command.JoinByInviteUseCase;
import com.minewaku.chatter.message.guild.api.command.KickMemberUseCase;
import com.minewaku.chatter.message.guild.api.command.LeaveGuildUseCase;
import com.minewaku.chatter.message.guild.api.command.RevokeInviteUseCase;
import com.minewaku.chatter.message.guild.api.command.TransferOwnershipUseCase;
import com.minewaku.chatter.message.guild.api.command.UnbanMemberUseCase;
import com.minewaku.chatter.message.guild.api.command.UpdateChannelUseCase;
import com.minewaku.chatter.message.guild.api.command.UpdateGuildUseCase;
import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException;
import com.minewaku.chatter.message.guild.api.exception.InviteNotFoundException;
import com.minewaku.chatter.message.guild.api.exception.InviteUnusableException;
import com.minewaku.chatter.message.guild.api.exception.NotAMemberException;
import com.minewaku.chatter.message.guild.api.exception.OwnerCannotLeaveException;
import com.minewaku.chatter.message.guild.api.exception.OwnerProtectedException;
import com.minewaku.chatter.message.guild.api.query.GetGuildUseCase;
import com.minewaku.chatter.message.guild.api.query.ListBansUseCase;
import com.minewaku.chatter.message.guild.api.query.ListInvitesUseCase;
import com.minewaku.chatter.message.guild.api.query.ListMembersUseCase;
import com.minewaku.chatter.message.guild.api.query.ListMyGuildsUseCase;
import com.minewaku.chatter.message.guild.api.view.ChannelView;
import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.guild.api.view.InviteView;
import com.minewaku.chatter.message.guild.api.view.MemberView;
import com.minewaku.chatter.message.presentation.shared.error.ApiExceptionHandler;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Routes, status codes and error bodies of the guild endpoints (contracts-http.md, "Guild context"). */
@WebMvcTest
class GuildWebTest {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");
    private static final GuildView GUILD = new GuildView(
            123456789012345678L, 1, "Guild", "", null, T0,
            List.of(new ChannelView(123456789012345679L, 123456789012345678L, "general", "", T0)));

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EnableWebSecurity
    @Import({
        GuildController.class,
        ChannelController.class,
        MemberController.class,
        InviteController.class,
        ApiExceptionHandler.class
    })
    static class App {}

    @Autowired
    private MockMvc mvc;

    @MockitoBean private CreateGuildUseCase createGuild;
    @MockitoBean private UpdateGuildUseCase updateGuild;
    @MockitoBean private DeleteGuildUseCase deleteGuild;
    @MockitoBean private GetGuildUseCase getGuild;
    @MockitoBean private ListMyGuildsUseCase listMyGuilds;
    @MockitoBean private TransferOwnershipUseCase transfer;
    @MockitoBean private CreateChannelUseCase createChannel;
    @MockitoBean private UpdateChannelUseCase updateChannel;
    @MockitoBean private DeleteChannelUseCase deleteChannel;
    @MockitoBean private ListMembersUseCase listMembers;
    @MockitoBean private LeaveGuildUseCase leave;
    @MockitoBean private KickMemberUseCase kick;
    @MockitoBean private BanMemberUseCase ban;
    @MockitoBean private UnbanMemberUseCase unban;
    @MockitoBean private ListBansUseCase listBans;
    @MockitoBean private CreateInviteUseCase createInvite;
    @MockitoBean private ListInvitesUseCase listInvites;
    @MockitoBean private RevokeInviteUseCase revokeInvite;
    @MockitoBean private JoinByInviteUseCase join;

    @Test
    void creatingAGuildAnswers201WithIdsAsStrings() throws Exception {
        when(createGuild.handle(new CreateGuildUseCase.Command(7, "Guild", null)))
                .thenReturn(new CreateGuildUseCase.Result(GUILD));

        mvc.perform(as(post("/api/v1/guilds").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Guild\"}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("123456789012345678"))
                .andExpect(jsonPath("$.channels[0].id").value("123456789012345679"));
    }

    @Test
    void anInvalidNameIs400NamingTheField() throws Exception {
        when(createGuild.handle(any()))
                .thenThrow(new InvalidValueException("name", "guild_name_blank", "Guild name must be 1 to 100 characters."));

        mvc.perform(as(post("/api/v1/guilds").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\" \"}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));
    }

    @Test
    void someoneElsesGuildIs403() throws Exception {
        when(getGuild.handle(any()))
                .thenThrow(new GuildAccessDeniedException(GuildAccessDeniedException.Reason.NOT_A_MEMBER));

        mvc.perform(as(get("/api/v1/guilds/5")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
    }

    @Test
    void aBadIdIs400() throws Exception {
        mvc.perform(as(get("/api/v1/guilds/abc"))).andExpect(status().isBadRequest());
    }

    @Test
    void atMeLeavesAndAnIdKicks() throws Exception {
        when(kick.handle(any())).thenReturn(new KickMemberUseCase.Result(true));

        mvc.perform(as(delete("/api/v1/guilds/5/members/@me"))).andExpect(status().isNoContent());
        mvc.perform(as(delete("/api/v1/guilds/5/members/9"))).andExpect(status().isNoContent());

        verify(leave).handle(new LeaveGuildUseCase.Command(7, 5));
        verify(kick).handle(new KickMemberUseCase.Command(7, 5, 9));
    }

    @Test
    void theOwnerLeavingIs409() throws Exception {
        when(leave.handle(any())).thenThrow(new OwnerCannotLeaveException());

        mvc.perform(as(delete("/api/v1/guilds/5/members/@me")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("owner_cannot_leave"));
    }

    @Test
    void kickingTheOwnerIs409() throws Exception {
        when(kick.handle(any())).thenThrow(new OwnerProtectedException());

        mvc.perform(as(delete("/api/v1/guilds/5/members/1")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("owner_protected"));
    }

    @Test
    void aBanNeedsNoBody() throws Exception {
        when(ban.handle(any())).thenReturn(new BanMemberUseCase.Result(false));

        mvc.perform(as(put("/api/v1/guilds/5/bans/9"))).andExpect(status().isNoContent());
        mvc.perform(as(put("/api/v1/guilds/5/bans/9")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"spam\"}")))
                .andExpect(status().isNoContent());

        verify(ban).handle(new BanMemberUseCase.Command(7, 5, 9, null));
        verify(ban).handle(new BanMemberUseCase.Command(7, 5, 9, "spam"));
    }

    @Test
    void transferringToANonMemberIs422() throws Exception {
        when(transfer.handle(any())).thenThrow(new NotAMemberException());

        mvc.perform(as(put("/api/v1/guilds/5/owner").contentType(MediaType.APPLICATION_JSON).content("{\"userId\":\"9\"}")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("not_a_member"));
    }

    @Test
    void joiningAnswersWithTheGuildOrTellsWhyNot() throws Exception {
        when(join.handle(new JoinByInviteUseCase.Command(7, "ABCDEFGH")))
                .thenReturn(new JoinByInviteUseCase.Result(GUILD, true));
        when(join.handle(new JoinByInviteUseCase.Command(7, "UNKNOWN1"))).thenThrow(new InviteNotFoundException());
        when(join.handle(new JoinByInviteUseCase.Command(7, "EXPIRED1")))
                .thenThrow(new InviteUnusableException(InviteUnusableException.Reason.EXPIRED));

        mvc.perform(as(post("/api/v1/invites/ABCDEFGH/join")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Guild"));
        mvc.perform(as(post("/api/v1/invites/UNKNOWN1/join"))).andExpect(status().isNotFound());
        mvc.perform(as(post("/api/v1/invites/EXPIRED1/join")))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("invite_unusable"));
    }

    @Test
    void anInviteWithoutBodyHasNoLimits() throws Exception {
        when(createInvite.handle(any())).thenReturn(new CreateInviteUseCase.Result(
                new InviteView("ABCDEFGH", 5, 7, null, 0, null, T0)));

        mvc.perform(as(post("/api/v1/guilds/5/invites")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("ABCDEFGH"))
                .andExpect(jsonPath("$.guildId").value("5"));

        verify(createInvite).handle(new CreateInviteUseCase.Command(7, 5, null, null));
    }

    @Test
    void membersArePaged() throws Exception {
        when(listMembers.handle(new ListMembersUseCase.Query(7, 5, 3L, 2)))
                .thenReturn(new ListMembersUseCase.Result(List.of(new MemberView(4, T0, false))));

        mvc.perform(as(get("/api/v1/guilds/5/members?after=3&limit=2")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userId").value("4"))
                .andExpect(jsonPath("$[0].owner").value(false));
    }

    @Test
    void channelsAreChangedByTheirOwnPath() throws Exception {
        when(updateChannel.handle(any())).thenReturn(new UpdateChannelUseCase.Result(GUILD.channels().get(0)));

        mvc.perform(as(patch("/api/v1/channels/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"t\"}")))
                .andExpect(status().isOk());
        mvc.perform(as(delete("/api/v1/channels/10"))).andExpect(status().isNoContent());

        verify(updateChannel).handle(new UpdateChannelUseCase.Command(7, 10, null, "t"));
        verify(deleteChannel).handle(new DeleteChannelUseCase.Command(7, 10));
    }

    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request) {
        return request.with(jwt().jwt(token -> token.subject("7"))).with(csrf());
    }
}
