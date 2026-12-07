package com.minewaku.chatter.message.presentation.guild.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minewaku.chatter.message.guild.api.command.CommitGuildIconUseCase;
import com.minewaku.chatter.message.guild.api.command.RemoveGuildIconUseCase;
import com.minewaku.chatter.message.guild.api.command.RequestGuildIconUploadUseCase;
import com.minewaku.chatter.message.guild.api.exception.GuildAccessDeniedException;
import com.minewaku.chatter.message.guild.api.exception.GuildIconRejectedException;
import com.minewaku.chatter.message.guild.api.exception.GuildIconRejectedException.Reason;
import com.minewaku.chatter.message.guild.api.view.GuildView;
import com.minewaku.chatter.message.presentation.shared.error.ApiExceptionHandler;
import com.minewaku.chatter.message.shared.exception.StorageUnavailableException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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

/** Routes, status codes and error bodies of the guild icon endpoints (contracts-http.md, research R18). */
@WebMvcTest
class GuildIconWebTest {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");
    private static final String IMAGE = "0193a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b";

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EnableWebSecurity
    @Import({GuildIconController.class, ApiExceptionHandler.class})
    static class App {}

    @Autowired
    private MockMvc mvc;

    @MockitoBean private RequestGuildIconUploadUseCase request;
    @MockitoBean private CommitGuildIconUseCase commit;
    @MockitoBean private RemoveGuildIconUseCase remove;

    @Test
    void aTicketCarriesTheImageIdAndWhatToSend() throws Exception {
        when(request.handle(new RequestGuildIconUploadUseCase.Command(7, 5, "image/png", 1000)))
                .thenReturn(new RequestGuildIconUploadUseCase.Result(
                        IMAGE, "https://r2.test/put", "PUT", Map.of("Content-Type", "image/png"), Map.of(), T0));

        mvc.perform(as(post("/api/v1/guilds/5/icon/upload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentType\":\"image/png\",\"size\":1000}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageId").value(IMAGE))
                .andExpect(jsonPath("$.method").value("PUT"))
                .andExpect(jsonPath("$.headers.Content-Type").value("image/png"))
                .andExpect(jsonPath("$.expiresAt").value("2026-12-05T10:00:00Z"));
    }

    @Test
    void aTicketWithoutASizeIs400() throws Exception {
        mvc.perform(as(post("/api/v1/guilds/5/icon/upload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentType\":\"image/png\"}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("size"));
        verifyNoInteractions(request);
    }

    @Test
    void aCommitAnswersTheGuildWithItsIcon() throws Exception {
        GuildView guild = new GuildView(5, 7, "Guild", "", IMAGE, T0, List.of());
        when(commit.handle(new CommitGuildIconUseCase.Command(7, 5, IMAGE)))
                .thenReturn(new CommitGuildIconUseCase.Result(guild, true));

        mvc.perform(as(post("/api/v1/guilds/5/icon/commit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageId\":\"" + IMAGE + "\"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("5"))
                .andExpect(jsonPath("$.iconId").value(IMAGE));
    }

    @ParameterizedTest
    @CsvSource({
        "UPLOAD_NOT_FOUND, 404, not_found",
        "UPLOAD_EXPIRED, 410, upload_expired",
        "UPLOAD_INCOMPLETE, 409, upload_incomplete",
        "FORMAT_NOT_ALLOWED, 422, image_rejected",
        "FILE_TOO_LARGE, 422, image_rejected",
        "DIMENSIONS_NOT_ALLOWED, 422, image_rejected",
        "UNREADABLE_IMAGE, 422, image_rejected"
    })
    void eachRefusalHasItsStatus(Reason reason, int status, String code) throws Exception {
        when(commit.handle(any())).thenThrow(new GuildIconRejectedException(reason));

        mvc.perform(as(post("/api/v1/guilds/5/icon/commit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageId\":\"" + IMAGE + "\"}")))
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.code").value(code));
    }

    @Test
    void aRefusedFileNamesTheIconField() throws Exception {
        when(commit.handle(any())).thenThrow(new GuildIconRejectedException(Reason.DIMENSIONS_NOT_ALLOWED));

        mvc.perform(as(post("/api/v1/guilds/5/icon/commit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageId\":\"" + IMAGE + "\"}")))
                .andExpect(jsonPath("$.errors[0].field").value("icon"));
    }

    @Test
    void aMemberWhoIsNotTheOwnerIs403() throws Exception {
        when(remove.handle(any()))
                .thenThrow(new GuildAccessDeniedException(GuildAccessDeniedException.Reason.NOT_THE_OWNER));

        mvc.perform(as(delete("/api/v1/guilds/5/icon"))).andExpect(status().isForbidden());
    }

    @Test
    void removingAnswers204() throws Exception {
        when(remove.handle(any())).thenReturn(new RemoveGuildIconUseCase.Result(false));

        mvc.perform(as(delete("/api/v1/guilds/5/icon"))).andExpect(status().isNoContent());
        verify(remove).handle(new RemoveGuildIconUseCase.Command(7, 5));
    }

    @Test
    void storageDownIs503() throws Exception {
        when(commit.handle(any())).thenThrow(new StorageUnavailableException("down"));

        mvc.perform(as(post("/api/v1/guilds/5/icon/commit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageId\":\"" + IMAGE + "\"}")))
                .andExpect(status().isServiceUnavailable());
    }

    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request) {
        return request.with(jwt().jwt(token -> token.subject("7"))).with(csrf());
    }
}
