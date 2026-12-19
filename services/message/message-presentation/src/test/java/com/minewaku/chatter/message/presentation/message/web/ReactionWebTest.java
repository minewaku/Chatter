package com.minewaku.chatter.message.presentation.message.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minewaku.chatter.message.message.api.command.AddReactionUseCase;
import com.minewaku.chatter.message.message.api.command.RemoveReactionUseCase;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException.Reason;
import com.minewaku.chatter.message.message.api.exception.MessageNotFoundException;
import com.minewaku.chatter.message.message.api.query.ListReactionUsersUseCase;
import com.minewaku.chatter.message.presentation.shared.error.ApiExceptionHandler;
import com.minewaku.chatter.message.shared.exception.InvalidValueException;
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

/** Routes, status codes and error bodies of the reaction endpoints (brief 018). */
@WebMvcTest
class ReactionWebTest {

    private static final long CHANNEL = 123456789012345679L;
    private static final String REACTION = "/api/v1/channels/123456789012345679/messages/42/reactions/{emoji}";

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EnableWebSecurity
    @Import({ReactionController.class, ApiExceptionHandler.class})
    static class App {}

    @Autowired
    private MockMvc mvc;

    @MockitoBean private AddReactionUseCase add;
    @MockitoBean private RemoveReactionUseCase remove;
    @MockitoBean private ListReactionUsersUseCase users;

    @Test
    void addingIs204WhetherOrNotItWasNew() throws Exception {
        when(add.handle(new AddReactionUseCase.Command(7, CHANNEL, 42, "👍")))
                .thenReturn(new AddReactionUseCase.Result(true), new AddReactionUseCase.Result(false));

        mvc.perform(as(put(REACTION + "/@me", "👍"))).andExpect(status().isNoContent());
        mvc.perform(as(put(REACTION + "/@me", "👍"))).andExpect(status().isNoContent());
    }

    @Test
    void aKeycapEmojiSurvivesThePath() throws Exception {
        when(add.handle(any())).thenReturn(new AddReactionUseCase.Result(true));

        mvc.perform(as(put(REACTION + "/@me", "#️⃣"))).andExpect(status().isNoContent());
        verify(add).handle(new AddReactionUseCase.Command(7, CHANNEL, 42, "#️⃣"));
    }

    @Test
    void removingOnesOwnNamesTheCaller() throws Exception {
        when(remove.handle(any())).thenReturn(new RemoveReactionUseCase.Result(false));

        mvc.perform(as(delete(REACTION + "/@me", "👍"))).andExpect(status().isNoContent());
        verify(remove).handle(new RemoveReactionUseCase.Command(7, CHANNEL, 42, "👍", 7));
    }

    @Test
    void removingAnothersNamesThem() throws Exception {
        when(remove.handle(any())).thenReturn(new RemoveReactionUseCase.Result(true));

        mvc.perform(as(delete(REACTION + "/9", "👍"))).andExpect(status().isNoContent());
        verify(remove).handle(new RemoveReactionUseCase.Command(7, CHANNEL, 42, "👍", 9));
    }

    @Test
    void usersAnswerIdsAsStrings() throws Exception {
        when(users.handle(new ListReactionUsersUseCase.Query(7, CHANNEL, 42, "👍", 5L, 2)))
                .thenReturn(new ListReactionUsersUseCase.Result(List.of(8L, 123456789012345680L)));

        mvc.perform(as(get(REACTION, "👍").param("after", "5").param("limit", "2")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].userId").value("8"))
                .andExpect(jsonPath("$[1].userId").value("123456789012345680"));
    }

    @Test
    void badValuesAre400NamingTheField() throws Exception {
        when(add.handle(any()))
                .thenThrow(new InvalidValueException("emoji", "emoji_invalid", "Reaction must be a single emoji."));

        mvc.perform(as(put(REACTION + "/@me", "abc")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("emoji"));
        mvc.perform(as(get(REACTION, "👍").param("limit", "many")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("limit"));
        mvc.perform(as(delete(REACTION + "/bob", "👍")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("userId"));
        verifyNoInteractions(users, remove);
    }

    @Test
    void refusalsAre403And404() throws Exception {
        when(add.handle(any()))
                .thenThrow(new MessageAccessDeniedException(Reason.NOT_A_MEMBER))
                .thenThrow(new MessageNotFoundException());
        when(remove.handle(any())).thenThrow(new MessageAccessDeniedException(Reason.NOT_THE_OWNER));

        mvc.perform(as(put(REACTION + "/@me", "👍"))).andExpect(status().isForbidden());
        mvc.perform(as(put(REACTION + "/@me", "👍"))).andExpect(status().isNotFound());
        mvc.perform(as(delete(REACTION + "/9", "👍"))).andExpect(status().isForbidden());
    }

    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request) {
        return request.with(jwt().jwt(token -> token.subject("7"))).with(csrf());
    }
}
