package com.minewaku.chatter.apigateway.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.minewaku.chatter.apigateway.model.RateLimitPolicy;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;

class RateLimitRulesTest {

    @Test
    void theShippedRulesMatchRealRequestPaths() throws Exception {
        var sources = new YamlPropertySourceLoader().load("bucket4j", new ClassPathResource("bucket4j.yml"));
        List<RateLimitPolicy> rules = new Binder(ConfigurationPropertySources.from(sources)).bind("app.rate-limit.rules", Bindable.listOf(RateLimitPolicy.class)).get();

        for (String path : List.of("/api/v1/auth/authenticate", "/api/v1/users/@me", "/api/v1/guilds/1")) {
            assertThat(rules).as(path).anyMatch(rule -> rule.pathMatches(path));
        }
    }
}
