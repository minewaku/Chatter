package com.minewaku.chatter.message.infrastructure.integration.presence;

import com.minewaku.chatter.message.message.internal.application.command.PresencePolicy;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Builds the core's presence policy from {@code message.presence.*}. */
@Configuration
@EnableConfigurationProperties(PresenceProperties.class)
public class PresencePolicyConfiguration {

    @Bean
    PresencePolicy presencePolicy(PresenceProperties properties) {
        return new PresencePolicy(
                properties.sessionLifetime(), properties.typingInterval(), properties.sweepBatchSize());
    }
}
