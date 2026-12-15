package com.minewaku.chatter.profile.presentation.profile.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.minewaku.chatter.profile.presentation.image.ImageUrlResolver;
import com.minewaku.chatter.profile.presentation.support.TestSecurityConfiguration;
import com.minewaku.chatter.profile.profile.api.command.SaveProfileUseCase;
import com.minewaku.chatter.profile.profile.api.exception.InvalidProfileValueException;
import com.minewaku.chatter.profile.profile.api.query.GetProfileUseCase;
import com.minewaku.chatter.profile.profile.api.query.GetProfilesUseCase;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ProfileController.class)
@Import({TestSecurityConfiguration.class, ImageUrlResolver.class})
@TestPropertySource(properties = "profile.images.public-base-url=https://img.test")
class ProfileControllerBatchReadTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private GetProfileUseCase getProfile;

    @MockitoBean
    private GetProfilesUseCase getProfiles;

    @MockitoBean
    private SaveProfileUseCase saveProfile;

    private static GetProfileUseCase.Result result(long userId, String name, boolean avatar) {
        return new GetProfileUseCase.Result(
                userId,
                name,
                "",
                avatar ? new GetProfileUseCase.ImageResult("abc", "profiles/" + userId + "/avatar/abc") : null,
                null,
                null,
                null);
    }

    private List<Long> askedFor() {
        ArgumentCaptor<GetProfilesUseCase.Query> query = ArgumentCaptor.forClass(GetProfilesUseCase.Query.class);
        verify(getProfiles).handle(query.capture());
        return query.getValue().userIds();
    }

    @Test
    void noTokenIsUnauthenticated() throws Exception {
        mvc.perform(get("/api/v1/profiles").param("ids", "1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
        verifyNoInteractions(getProfiles);
    }

    @Test
    void returnsAnArrayOfProfilesWithAddressesAndNullsWritten() throws Exception {
        when(getProfiles.handle(any()))
                .thenReturn(new GetProfilesUseCase.Result(List.of(result(5, "Five", true), result(6, "", false))));

        String body = mvc.perform(get("/api/v1/profiles?ids=5,6").with(jwt().jwt(token -> token.subject("1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].userId").value("5"))
                .andExpect(jsonPath("$[0].displayName").value("Five"))
                .andExpect(jsonPath("$[0].avatarUrl").value("https://img.test/profiles/5/avatar/abc"))
                .andExpect(jsonPath("$[1].userId").value("6"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(body).contains("\"avatarUrl\":null").contains("\"createdAt\":null");
        assertThat(askedFor()).containsExactly(5L, 6L);
    }

    @Test
    void repeatedParametersWorkLikeACommaSeparatedList() throws Exception {
        when(getProfiles.handle(any())).thenReturn(new GetProfilesUseCase.Result(List.of()));

        mvc.perform(get("/api/v1/profiles?ids=9&ids=3&ids=9").with(jwt().jwt(token -> token.subject("1"))))
                .andExpect(status().isOk());

        assertThat(askedFor()).containsExactly(9L, 3L, 9L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "0", "-5", "99999999999999999999", "1,,2", "1,x"})
    void aBadIdIsAValidationFailure(String ids) throws Exception {
        mvc.perform(get("/api/v1/profiles").param("ids", ids).with(jwt().jwt(token -> token.subject("1"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.errors[0].field").value("ids"));
        verifyNoInteractions(getProfiles);
    }

    @Test
    void noIdsReachesTheCoreAsAnEmptyList() throws Exception {
        when(getProfiles.handle(any()))
                .thenThrow(new InvalidProfileValueException("ids", "ids_count", "The ids must name 1 to 100 users."));

        mvc.perform(get("/api/v1/profiles").with(jwt().jwt(token -> token.subject("1"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"))
                .andExpect(jsonPath("$.errors[0].field").value("ids"))
                .andExpect(jsonPath("$.errors[0].message").value("The ids must name 1 to 100 users."));

        assertThat(askedFor()).isEmpty();
    }
}
