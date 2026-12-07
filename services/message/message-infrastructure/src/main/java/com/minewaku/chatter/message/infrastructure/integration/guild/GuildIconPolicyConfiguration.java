package com.minewaku.chatter.message.infrastructure.integration.guild;

import com.minewaku.chatter.message.guild.internal.application.GuildIconPolicy;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Builds the core's guild icon policy from {@code message.guild-icons.*}. */
@Configuration
@EnableConfigurationProperties(GuildIconProperties.class)
public class GuildIconPolicyConfiguration {

    @Bean
    GuildIconPolicy guildIconPolicy(GuildIconProperties properties) {
        Set<String> formats = properties.allowedFormats().stream()
                .map(format -> format.strip().toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
        return new GuildIconPolicy(
                properties.maxBytes().toBytes(),
                properties.maxDimension(),
                formats,
                properties.ticketLifetime(),
                properties.grace(),
                Math.toIntExact(properties.inspectBytes().toBytes()),
                properties.sweep().batchSize(),
                properties.sweep().retryDelay());
    }
}
