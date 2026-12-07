package com.minewaku.chatter.message.presentation.presence.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException;
import com.minewaku.chatter.message.message.api.command.StartTypingUseCase;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.api.query.ListOnlineMembersUseCase;
import com.minewaku.chatter.message.presentation.message.web.TypingController;
import com.minewaku.chatter.message.presentation.shared.error.ApiExceptionHandler;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Routes, status codes and bodies of the typing and presence endpoints. */
@WebMvcTest
class PresenceWebTest {

    private static final long CHANNEL = 123456789012345679L;
    private static final long GUILD = 123456789012345678L;

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EnableWebSecurity
    @Import({TypingController.class, PresenceController.class, ApiExceptionHandler.class})
    static class App {}

    @Autowired
    private MockMvc mvc;

    @MockitoBean private StartTypingUseCase typing;
    @MockitoBean private ListOnlineMembersUseCase onlineMembers;

    @Test
    void typingIs204() throws Exception {
        when(typing.handle(any())).thenReturn(new StartTypingUseCase.Result(true));

        mvc.perform(as(post("/api/v1/channels/" + CHANNEL + "/typing"))).andExpect(status().isNoContent());

        verify(typing).handle(new StartTypingUseCase.Command(7, CHANNEL));
    }

    @Test
    void typingWhereTheCallerIsNoMemberIs403() throws Exception {
        when(typing.handle(any()))
                .thenThrow(new MessageAccessDeniedException(MessageAccessDeniedException.Reason.NOT_A_MEMBER));

        mvc.perform(as(post("/api/v1/channels/" + CHANNEL + "/typing"))).andExpect(status().isForbidden());
    }

    @Test
    void typingInABadChannelIdIs400() throws Exception {
        mvc.perform(as(post("/api/v1/channels/abc/typing")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("channelId"));
        verifyNoInteractions(typing);
    }

    @Test
    void presencesListTheOnlineMembersWithIdsAsStrings() throws Exception {
        when(onlineMembers.handle(new ListOnlineMembersUseCase.Query(7, GUILD)))
                .thenReturn(new ListOnlineMembersUseCase.Result(List.of(7L, 123456789012345690L)));

        mvc.perform(as(get("/api/v1/guilds/" + GUILD + "/presences")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].userId").value("123456789012345690"))
                .andExpect(jsonPath("$[1].status").value("online"));
    }

    @Test
    void presencesOfAGuildTheCallerIsNotInAre403() throws Exception {
        when(onlineMembers.handle(any()))
                .thenThrow(new GuildAccessDeniedException(GuildAccessDeniedException.Reason.NOT_A_MEMBER));

        mvc.perform(as(get("/api/v1/guilds/" + GUILD + "/presences"))).andExpect(status().isForbidden());
    }

    @Test
    void withoutATokenIs401() throws Exception {
        mvc.perform(get("/api/v1/guilds/" + GUILD + "/presences")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/channels/" + CHANNEL + "/typing").with(csrf())).andExpect(status().isUnauthorized());
    }

    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request) {
        return request.with(jwt().jwt(token -> token.subject("7"))).with(csrf());
    }
}
