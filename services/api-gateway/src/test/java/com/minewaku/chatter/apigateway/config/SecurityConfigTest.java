package com.minewaku.chatter.apigateway.config;

import com.minewaku.chatter.apigateway.config.properties.VaultJwtProperties;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.server.WebFilterChainProxy;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

class SecurityConfigTest {

    private static AnnotationConfigApplicationContext context;
    private static WebTestClient client;

    @BeforeAll
    static void start() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String publicKey = Base64.getEncoder().encodeToString(generator.generateKeyPair().getPublic().getEncoded());

        context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of("public-key", publicKey)));
        context.register(VaultJwtProperties.class, SecurityConfig.class);
        context.refresh();

        client = WebTestClient.bindToWebHandler(exchange -> {
            exchange.getResponse().setStatusCode(HttpStatus.NO_CONTENT);
            return Mono.empty();
        }).webFilter(new WebFilterChainProxy(context.getBean(SecurityWebFilterChain.class))).build();
    }

    @AfterAll
    static void stop() {
        context.close();
    }

    @Test
    void requestsPassWithoutAToken() {
        client.post().uri("/api/v1/auth/refresh").exchange().expectStatus().isNoContent();
        client.get().uri("/api/v1/sessions").exchange().expectStatus().isNoContent();
    }

    @Test
    void anUnusableTokenIsLeftForTheServiceToJudge() {
        client.post().uri("/api/v1/auth/refresh").header("Authorization", "Bearer not-a-token").exchange().expectStatus().isNoContent();
    }

    @Test
    void theActuatorIsNotReachable() {
        client.get().uri("/actuator/env").exchange().expectStatus().isUnauthorized();
        client.post().uri("/actuator/loggers/ROOT").exchange().expectStatus().isUnauthorized();
    }
}
