package com.minewaku.chatter.message.infrastructure.integration.attachment;

import com.minewaku.chatter.message.message.internal.application.command.AttachmentPolicy;
import com.minewaku.chatter.message.message.internal.application.command.SweepPolicy;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Builds the core's attachment and sweep policies from {@code message.attachments.*}. */
@Configuration
@EnableConfigurationProperties(AttachmentProperties.class)
public class AttachmentPolicyConfiguration {

    @Bean
    AttachmentPolicy attachmentPolicy(AttachmentProperties properties) {
        return new AttachmentPolicy(
                properties.maxBytes(),
                properties.ticketLifetime(),
                properties.uploadedLifetime(),
                properties.grace(),
                properties.inspectBytes());
    }

    @Bean
    SweepPolicy sweepPolicy(AttachmentProperties properties) {
        return new SweepPolicy(properties.sweep().batchSize(), properties.sweep().retryDelay());
    }
}
