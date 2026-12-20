package com.minewaku.chatter.identityaccess.presentation.passwordreset.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minewaku.chatter.identityaccess.presentation.SliceSecurityConfiguration;
import com.minewaku.chatter.identityaccess.presentation.shared.error.ApiAccessDeniedHandler;
import com.minewaku.chatter.identityaccess.presentation.shared.error.ApiAuthenticationEntryPoint;
import com.minewaku.chatter.identityaccess.shared.exception.TooManyAttemptsException;
import com.minewaku.chatter.identityaccess.user.api.command.RequestPasswordResetUseCase;
import com.minewaku.chatter.identityaccess.user.api.command.ResetPasswordUseCase;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(PasswordResetController.class)
@Import({SliceSecurityConfiguration.class, ApiAuthenticationEntryPoint.class, ApiAccessDeniedHandler.class})
class PasswordResetControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    RequestPasswordResetUseCase requestReset;

    @MockitoBean
    ResetPasswordUseCase resetPassword;

    private ResultActions send(String path, String json) throws Exception {
        return mvc.perform(post("/api/v1/auth/password-reset/" + path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    @Test
    void aRequestIsAcceptedWithNoBody() throws Exception {
        send("request", "{\"email\":\"person@example.com\"}")
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));

        verify(requestReset).handle(new RequestPasswordResetUseCase.Command("person@example.com"));
    }

    @Test
    void aMalformedAddressIsRefusedAgainstItsField() throws Exception {
        send("request", "{\"email\":\"nope\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.errors[0].field").value("email"));

        verifyNoInteractions(requestReset);
    }

    @Test
    void askingTooOftenSaysWhenToComeBack() throws Exception {
        when(requestReset.handle(any())).thenThrow(new TooManyAttemptsException(Duration.ofSeconds(60)));

        send("request", "{\"email\":\"person@example.com\"}")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "60"));
    }

    @Test
    void aGoodTokenAnswersNoContentAndADeadOneIsInvalid() throws Exception {
        String body = "{\"token\":\"t\",\"newPassword\":\"NewPassword2@\"}";
        when(resetPassword.handle(any()))
                .thenReturn(new ResetPasswordUseCase.Result(true))
                .thenReturn(new ResetPasswordUseCase.Result(false));

        send("confirm", body).andExpect(status().isNoContent());
        send("confirm", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_or_expired_token"));
    }

    @Test
    void aWeakPasswordOrAMissingTokenNeverReachesTheUseCase() throws Exception {
        send("confirm", "{\"token\":\"t\",\"newPassword\":\"weak\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("newPassword"));
        send("confirm", "{\"newPassword\":\"NewPassword2@\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("token"));

        verifyNoInteractions(resetPassword);
    }
}
