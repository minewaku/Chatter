package com.minewaku.chatter.identityaccess.infrastructure.adapter.outbound.verification.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class VerificationLinkFactoryTest {

    @Test
    void buildsBaseUrlPathAndTokenWithDefaults() {
        var factory = new VerificationLinkFactory(new VerificationMailProperties(null, null, null, null, null, null, null, null));

        assertThat(factory.linkFor("tok123"))
                .isEqualTo("http://localhost:5100/verify-email/confirm?token=tok123");
    }

    @Test
    void honoursTheConfiguredPublicBaseUrl() {
        var factory = new VerificationLinkFactory(
                new VerificationMailProperties(null, null, "https://chatter.example.com", "/verify", null, null, null, null));

        assertThat(factory.linkFor("abc")).isEqualTo("https://chatter.example.com/verify?token=abc");
    }

    @Test
    void normalisesTrailingSlashAndMissingLeadingSlash() {
        var factory = new VerificationLinkFactory(
                new VerificationMailProperties(null, null, "https://chatter.example.com/", "verify", null, null, null, null));

        assertThat(factory.linkFor("abc")).isEqualTo("https://chatter.example.com/verify?token=abc");
    }

    @Test
    void encodesTheToken() {
        var factory = new VerificationLinkFactory(new VerificationMailProperties(null, null, null, null, null, null, null, null));

        assertThat(factory.linkFor("a+b/c d")).endsWith("?token=a%2Bb%2Fc+d");
    }

    @Test
    void rejectsABaseUrlThatIsNotAnAbsoluteHttpUrl() {
        assertThatThrownBy(() -> new VerificationMailProperties(null, null, "not-a-url", null, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("identity-access.verification.mail.public-base-url");
    }

    @Test
    void buildsTheEmailChangeLinkWithTheDefaultPath() {
        var factory = new VerificationLinkFactory(new VerificationMailProperties(null, null, null, null, null, null, null, null));

        assertThat(factory.emailChangeLinkFor("tok123"))
                .isEqualTo("http://localhost:5100/email-change/confirm?token=tok123");
    }

    @Test
    void honoursTheConfiguredEmailChangePathAndNormalisesSlashes() {
        var factory = new VerificationLinkFactory(new VerificationMailProperties(
                null, null, "https://chatter.example.com/", "/verify", "Subject", "confirm-email", null, null));

        assertThat(factory.emailChangeLinkFor("a+b"))
                .isEqualTo("https://chatter.example.com/confirm-email?token=a%2Bb");
        assertThat(factory.linkFor("abc")).isEqualTo("https://chatter.example.com/verify?token=abc");
    }

    @Test
    void theEmailChangeDefaultsApplyToSubjectAndPath() {
        var properties = new VerificationMailProperties(null, null, null, null, " ", "", null, null);

        assertThat(properties.emailChangeSubject()).isEqualTo("Confirm your new Chatter email");
        assertThat(properties.emailChangeConfirmPath()).isEqualTo("/email-change/confirm");
    }

    @Test
    void buildsThePasswordResetLinkFromTheDefaultOrTheConfiguredPath() {
        var defaults = new VerificationMailProperties(null, null, null, null, null, null, null, null);
        var configured = new VerificationMailProperties(
                null, null, "https://chatter.example.com/", null, null, null, "Subject", "new-password");

        assertThat(new VerificationLinkFactory(defaults).passwordResetLinkFor("tok123"))
                .isEqualTo("http://localhost:5100/reset-password?token=tok123");
        assertThat(new VerificationLinkFactory(configured).passwordResetLinkFor("a+b"))
                .isEqualTo("https://chatter.example.com/new-password?token=a%2Bb");
    }
}
