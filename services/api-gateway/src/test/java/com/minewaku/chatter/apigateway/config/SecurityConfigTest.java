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
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of("public-key", publicKey,
                "app.cors.allowed-origins", "https://app.example.com, http://localhost:*")));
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
    void aConfiguredOriginIsAccepted() {
        for (String origin : new String[] {"https://app.example.com", "http://localhost:5100"}) {
            client.post().uri("http://gateway.test/api/v1/auth/refresh").header("Origin", origin).exchange()
                    .expectStatus().isNoContent()
                    .expectHeader().valueEquals("Access-Control-Allow-Origin", origin)
                    .expectHeader().valueEquals("Access-Control-Allow-Credentials", "true");
        }
    }

    @Test
    void aForeignOriginIsRefused() {
        client.post().uri("http://gateway.test/api/v1/auth/refresh").header("Origin", "https://evil.example.com").exchange()
                .expectStatus().isForbidden()
                .expectHeader().doesNotExist("Access-Control-Allow-Origin");
    }

    @Test
    void aPreflightIsAnsweredByTheGateway() {
        client.options().uri("http://gateway.test/api/v1/guilds").header("Origin", "https://app.example.com")
                .header("Access-Control-Request-Method", "POST").header("Access-Control-Request-Headers", "Authorization").exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", "https://app.example.com");
    }

    @Test
    void theActuatorIsNotReachable() {
        client.get().uri("/actuator/env").exchange().expectStatus().isUnauthorized();
        client.post().uri("/actuator/loggers/ROOT").exchange().expectStatus().isUnauthorized();
    }
}
