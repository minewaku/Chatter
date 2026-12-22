package com.minewaku.chatter.message.infrastructure.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code publicEndpoints} are path patterns reachable without a token; everything else needs a valid one.
 */
@ConfigurationProperties("message.security")
public record SecurityProperties(List<String> publicEndpoints) {

    public SecurityProperties {
        if (publicEndpoints == null) {
            publicEndpoints = List.of();
        }
    }
}
