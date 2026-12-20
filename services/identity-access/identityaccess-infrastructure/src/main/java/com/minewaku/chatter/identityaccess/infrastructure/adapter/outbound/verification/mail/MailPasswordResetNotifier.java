package com.minewaku.chatter.identityaccess.infrastructure.adapter.outbound.verification.mail;

import com.minewaku.chatter.identityaccess.shared.exception.MailDeliveryException;
import com.minewaku.chatter.identityaccess.user.internal.model.Email;
import com.minewaku.chatter.identityaccess.user.internal.port.PasswordResetNotifier;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

/**
 * Sends the password reset link to the account's address. It lives next to the registration notifier because
 * both share the dispatcher, the base URL, the link rules, and the failure type. Delivery goes through
 * {@link MailDispatcher} (bounded retries, behind the mail breaker), and failures never include the token or the link.
 */
@Component
public class MailPasswordResetNotifier implements PasswordResetNotifier {

    private static final String TEMPLATE = "password-reset";
    private static final DateTimeFormatter EXPIRY_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    private final MailDispatcher mail;
    private final ITemplateEngine templates;
    private final VerificationLinkFactory links;
    private final VerificationMailProperties properties;

    MailPasswordResetNotifier(
            MailDispatcher mail,
            ITemplateEngine templates,
            VerificationLinkFactory links,
            VerificationMailProperties properties) {
        this.mail = mail;
        this.templates = templates;
        this.links = links;
        this.properties = properties;
    }

    @Override
    public void sendPasswordReset(Email email, String rawToken, Instant expiresAt) {
        Context context = new Context();
        context.setVariable("link", links.passwordResetLinkFor(rawToken));
        context.setVariable("expiresAt", EXPIRY_FORMAT.format(expiresAt));
        String html = templates.process(TEMPLATE, context);
        try {
            MimeMessage message = mail.newMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(properties.from());
            helper.setTo(email.value());
            helper.setSubject(properties.passwordResetSubject());
            helper.setText(html, true);
            mail.send(message);
        } catch (MessagingException e) {
            throw new MailDeliveryException(e);
        }
    }
}
