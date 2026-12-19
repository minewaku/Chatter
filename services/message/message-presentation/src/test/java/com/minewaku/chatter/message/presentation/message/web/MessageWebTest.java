package com.minewaku.chatter.message.presentation.message.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minewaku.chatter.message.message.api.command.CompleteAttachmentUploadUseCase;
import com.minewaku.chatter.message.message.api.command.DeleteMessageUseCase;
import com.minewaku.chatter.message.message.api.command.EditMessageUseCase;
import com.minewaku.chatter.message.message.api.command.RequestAttachmentUploadsUseCase;
import com.minewaku.chatter.message.message.api.command.SendMessageUseCase;
import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException;
import com.minewaku.chatter.message.message.api.exception.AttachmentUploadRejectedException.Reason;
import com.minewaku.chatter.message.message.api.exception.MessageAccessDeniedException;
import com.minewaku.chatter.message.message.api.exception.MessageNotFoundException;
import com.minewaku.chatter.message.message.api.query.ReadHistoryUseCase;
import com.minewaku.chatter.message.presentation.attachment.web.AttachmentController;
import com.minewaku.chatter.message.presentation.shared.error.ApiExceptionHandler;
import com.minewaku.chatter.message.shared.exception.StorageUnavailableException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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

/** Routes, status codes and error bodies of the message and attachment endpoints (contracts-http.md). */
@WebMvcTest
class MessageWebTest {

    private static final Instant T0 = Instant.parse("2026-12-07T10:00:00Z");
    private static final String MESSAGES = "/api/v1/channels/123456789012345679/messages";
    private static final long CHANNEL = 123456789012345679L;
    private static final String ATTACHMENT = "0193a000-0000-7000-8000-000000000001";

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EnableWebSecurity
    @Import({MessageController.class, AttachmentController.class, ApiExceptionHandler.class})
    static class App {}

    @Autowired
    private MockMvc mvc;

    @MockitoBean private SendMessageUseCase send;
    @MockitoBean private EditMessageUseCase edit;
    @MockitoBean private DeleteMessageUseCase delete;
    @MockitoBean private ReadHistoryUseCase history;
    @MockitoBean private RequestAttachmentUploadsUseCase requestUploads;
    @MockitoBean private CompleteAttachmentUploadUseCase completeUpload;

    @Test
    void historyAnswersIdsAsStrings() throws Exception {
        when(history.handle(new ReadHistoryUseCase.Query(7, CHANNEL, 900L, null, null, 20)))
                .thenReturn(new ReadHistoryUseCase.Result(List.of(new ReadHistoryUseCase.MessageView(
                        123456789012345680L, CHANNEL, 7, "hi", null,
                        List.of(new ReadHistoryUseCase.AttachmentView(ATTACHMENT, "a.png", "image/png", 10, 4, 3)),
                        T0, null, List.of(new ReadHistoryUseCase.ReactionView("👍", 2, true))))));

        mvc.perform(as(get(MESSAGES).param("before", "900").param("limit", "20")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("123456789012345680"))
                .andExpect(jsonPath("$[0].authorId").value("7"))
                .andExpect(jsonPath("$[0].attachments[0].id").value(ATTACHMENT))
                .andExpect(jsonPath("$[0].attachments[0].width").value(4))
                .andExpect(jsonPath("$[0].reactions[0].emoji").value("👍"))
                .andExpect(jsonPath("$[0].reactions[0].count").value(2))
                .andExpect(jsonPath("$[0].reactions[0].me").value(true));
    }

    @Test
    void aLimitThatIsNotANumberIs400() throws Exception {
        mvc.perform(as(get(MESSAGES).param("limit", "many")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("limit"));
        verifyNoInteractions(history);
    }

    @Test
    void aBadChannelIdIs400() throws Exception {
        mvc.perform(as(get("/api/v1/channels/abc/messages")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("channelId"));
    }

    @Test
    void withoutATokenIs401() throws Exception {
        mvc.perform(get(MESSAGES)).andExpect(status().isUnauthorized());
    }

    @Test
    void aNewMessageIs201AndARepeatIs200() throws Exception {
        when(send.handle(new SendMessageUseCase.Command(7, CHANNEL, "hi", 5L, List.of(ATTACHMENT), "n1")))
                .thenReturn(new SendMessageUseCase.Result(42, false), new SendMessageUseCase.Result(42, true));
        String body = "{\"content\":\"hi\",\"replyTo\":\"5\",\"attachmentIds\":[\"" + ATTACHMENT + "\"],\"nonce\":\"n1\"}";

        mvc.perform(as(post(MESSAGES).contentType(MediaType.APPLICATION_JSON).content(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.messageId").value("42"))
                .andExpect(jsonPath("$.repeated").value(false));
        mvc.perform(as(post(MESSAGES).contentType(MediaType.APPLICATION_JSON).content(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.repeated").value(true));
    }

    @Test
    void sendingAsAStrangerIs403() throws Exception {
        when(send.handle(any())).thenThrow(
                new MessageAccessDeniedException(MessageAccessDeniedException.Reason.NOT_A_MEMBER));

        mvc.perform(as(post(MESSAGES).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"hi\"}")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
    }

    @Test
    void anAttachmentThatCannotBeSentIs409() throws Exception {
        when(send.handle(any())).thenThrow(new AttachmentUploadRejectedException(Reason.ATTACHMENT_NOT_USABLE));

        mvc.perform(as(post(MESSAGES).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"hi\"}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("attachment_not_usable"));
    }

    @Test
    void editingAnswersWhetherAnythingChanged() throws Exception {
        when(edit.handle(new EditMessageUseCase.Command(7, CHANNEL, 42, "new", null)))
                .thenReturn(new EditMessageUseCase.Result(true));

        mvc.perform(as(patch(MESSAGES + "/42").contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"new\"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.changed").value(true));
    }

    @Test
    void editingAMissingMessageIs404() throws Exception {
        when(edit.handle(any())).thenThrow(new MessageNotFoundException());

        mvc.perform(as(patch(MESSAGES + "/42").contentType(MediaType.APPLICATION_JSON).content("{}")))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletingIs204() throws Exception {
        when(delete.handle(any())).thenReturn(new DeleteMessageUseCase.Result(false));

        mvc.perform(as(delete(MESSAGES + "/42"))).andExpect(status().isNoContent());
        verify(delete).handle(new DeleteMessageUseCase.Command(7, CHANNEL, 42));
    }

    @Test
    void anUploadRequestAnswersOneTicketPerFile() throws Exception {
        when(requestUploads.handle(new RequestAttachmentUploadsUseCase.Command(
                        7, CHANNEL, List.of(new RequestAttachmentUploadsUseCase.FileToUpload("a.png", "image/png", 10L)))))
                .thenReturn(new RequestAttachmentUploadsUseCase.Result(List.of(new RequestAttachmentUploadsUseCase.Ticket(
                        ATTACHMENT, "https://r2/put", "PUT", Map.of("Content-Type", "image/png"), Map.of(), T0))));

        mvc.perform(as(post("/api/v1/channels/123456789012345679/attachments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"files\":[{\"fileName\":\"a.png\",\"contentType\":\"image/png\",\"size\":10}]}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tickets[0].attachmentId").value(ATTACHMENT))
                .andExpect(jsonPath("$.tickets[0].method").value("PUT"))
                .andExpect(jsonPath("$.tickets[0].headers['Content-Type']").value("image/png"));
    }

    @Test
    void anUploadRequestWithoutFilesIs400() throws Exception {
        mvc.perform(as(post("/api/v1/channels/123456789012345679/attachments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"files\":[]}")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(requestUploads);
    }

    @Test
    void aFileTooLargeIs422NamingTheRule() throws Exception {
        when(requestUploads.handle(any())).thenThrow(new AttachmentUploadRejectedException(Reason.FILE_TOO_LARGE));

        mvc.perform(as(post("/api/v1/channels/123456789012345679/attachments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"files\":[{\"fileName\":\"a.bin\",\"contentType\":\"a/b\",\"size\":99999999}]}")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("attachment_rejected"))
                .andExpect(jsonPath("$.errors[0].field").value("attachment"));
    }

    @Test
    void completingAnswersWhatTheFileIs() throws Exception {
        when(completeUpload.handle(new CompleteAttachmentUploadUseCase.Command(7, ATTACHMENT)))
                .thenReturn(new CompleteAttachmentUploadUseCase.Result(
                        ATTACHMENT, "a.jpg", "image/png", 800, 640, 480, false));

        mvc.perform(as(post("/api/v1/attachments/" + ATTACHMENT + "/complete")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.height").value(480));
    }

    @Test
    void completionStatusesTellTheClientWhatToDo() throws Exception {
        String complete = "/api/v1/attachments/" + ATTACHMENT + "/complete";
        when(completeUpload.handle(any()))
                .thenThrow(new AttachmentUploadRejectedException(Reason.UPLOAD_INCOMPLETE))
                .thenThrow(new AttachmentUploadRejectedException(Reason.UPLOAD_EXPIRED))
                .thenThrow(new AttachmentUploadRejectedException(Reason.UPLOAD_NOT_FOUND))
                .thenThrow(new StorageUnavailableException("down"));

        mvc.perform(as(post(complete))).andExpect(status().isConflict());
        mvc.perform(as(post(complete))).andExpect(status().isGone());
        mvc.perform(as(post(complete))).andExpect(status().isNotFound());
        mvc.perform(as(post(complete))).andExpect(status().isServiceUnavailable());
    }

    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request) {
        return request.with(jwt().jwt(token -> token.subject("7"))).with(csrf());
    }
}
