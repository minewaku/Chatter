package com.minewaku.chatter.identityaccess.infrastructure.adapter.outbound.verification.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.identityaccess.emailverification.internal.port.VerificationNotifier;
import com.minewaku.chatter.identityaccess.user.internal.model.Email;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

@ExtendWith(OutputCaptureExtension.class)
class MailVerificationNotifierTest {

    private static final String TOKEN = "super-secret-raw-token";

    static JavaMailSender sender;

    @Configuration
    static class Config {

        /** The same retry as production (1 attempt + 3 retries), with a negligible delay, behind a closed breaker. */
        @Bean
        MailDispatcher dispatcher(JavaMailSender mailSender) {
            return new MailDispatcher(
                    mailSender,
                    CircuitBreaker.ofDefaults("mail-test"),
                    RetryPolicy.builder()
                            .maxRetries(3)
                            .delay(Duration.ofMillis(1))
                            .includes(MailException.class)
                            .build());
        }

        @Bean
        JavaMailSender mailSender() {
            return sender;
        }

        @Bean
        SpringTemplateEngine templateEngine() {
            ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
            resolver.setPrefix("templates/");
            resolver.setSuffix(".html");
            resolver.setTemplateMode(TemplateMode.HTML);
            resolver.setCharacterEncoding("UTF-8");
            SpringTemplateEngine engine = new SpringTemplateEngine();
            engine.setTemplateResolver(resolver);
            return engine;
        }

        @Bean
        VerificationMailProperties properties() {
            return new VerificationMailProperties(
                    "sender@chatter.test",
                    "Please verify",
                    "https://chatter.test",
                    "/confirm",
                    "Confirm the new address",
                    "/confirm-email-change", null, null);
        }

        @Bean
        VerificationLinkFactory linkFactory(VerificationMailProperties properties) {
            return new VerificationLinkFactory(properties);
        }

        @Bean
        MailVerificationNotifier notifier(
                MailDispatcher dispatcher,
                SpringTemplateEngine templates,
                VerificationLinkFactory links,
                VerificationMailProperties properties) {
            return new MailVerificationNotifier(dispatcher, templates, links, properties);
        }
    }

    private AnnotationConfigApplicationContext context;
    private VerificationNotifier notifier;

    @BeforeEach
    void setUp() {
        sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage((Session) null));
        context = new AnnotationConfigApplicationContext(Config.class);
        notifier = context.getBean(VerificationNotifier.class);
    }

    @AfterEach
    void tearDown() {
        context.close();
    }

    @Test
    void sendsOneMessageWithTheConfiguredHeadersAndTheVerificationLink() throws Exception {
        notifier.sendVerification(new Email("alice@example.com"), TOKEN, Instant.parse("2026-12-24T12:30:00Z"));

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender, times(1)).send(sent.capture());
        MimeMessage message = sent.getValue();
        assertThat(message.getFrom()[0].toString()).isEqualTo("sender@chatter.test");
        assertThat(message.getAllRecipients()[0].toString()).isEqualTo("alice@example.com");
        assertThat(message.getSubject()).isEqualTo("Please verify");
        assertThat(String.valueOf(message.getContent()))
                .contains("https://chatter.test/confirm?token=" + TOKEN)
                .contains("2026-12-24 12:30 UTC");
    }

    @Test
    void retriesAndSucceedsAfterTransientFailures() {
        doThrow(new MailSendException("smtp down"))
                .doThrow(new MailSendException("smtp down"))
                .doNothing()
                .when(sender)
                .send(any(MimeMessage.class));

        notifier.sendVerification(
                new Email("alice@example.com"), TOKEN, Instant.now().plusSeconds(60));

        verify(sender, times(3)).send(any(MimeMessage.class));
    }

    @Test
    void givesUpAfterFourAttemptsAndNeverExposesTheToken(CapturedOutput output) {
        doThrow(new MailSendException("smtp down")).when(sender).send(any(MimeMessage.class));

        Throwable failure = org.assertj.core.api.Assertions.catchThrowable(() -> notifier.sendVerification(
                new Email("alice@example.com"), TOKEN, Instant.now().plusSeconds(60)));

        assertThat(failure).isNotNull();
        verify(sender, times(4)).send(any(MimeMessage.class));
        for (Throwable t = failure; t != null; t = t.getCause()) {
            assertThat(String.valueOf(t.getMessage())).doesNotContain(TOKEN);
        }
        assertThat(output.getAll()).doesNotContain(TOKEN);
    }

    @Test
    void doesNotRetryWhenTheMessageSucceedsTheFirstTime() {
        doNothing().when(sender).send(any(MimeMessage.class));

        notifier.sendVerification(
                new Email("alice@example.com"), TOKEN, Instant.now().plusSeconds(60));

        verify(sender, times(1)).send(any(MimeMessage.class));
        assertThatThrownBy(() -> {
                    throw new IllegalStateException("sanity");
                })
                .isInstanceOf(IllegalStateException.class);
    }
}
