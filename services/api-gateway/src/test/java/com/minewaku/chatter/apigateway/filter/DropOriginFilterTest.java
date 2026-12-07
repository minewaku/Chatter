package com.minewaku.chatter.apigateway.filter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

class DropOriginFilterTest {

    private final DropOriginFilter filter = new DropOriginFilter();

    private HttpHeaders forwarded(MockServerHttpRequest request) {
        AtomicReference<ServerWebExchange> passed = new AtomicReference<>();
        filter.filter(MockServerWebExchange.from(request), exchange -> {
            passed.set(exchange);
            return Mono.empty();
        }).block();
        return passed.get().getRequest().getHeaders();
    }

    @Test
    void theOriginIsNotForwarded() {
        HttpHeaders headers = forwarded(MockServerHttpRequest.get("/api/v1/guilds")
                .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                .header(HttpHeaders.AUTHORIZATION, "Bearer token")
                .build());

        assertThat(headers.containsKey(HttpHeaders.ORIGIN)).isFalse();
        assertThat(headers.getFirst(HttpHeaders.AUTHORIZATION)).isEqualTo("Bearer token");
    }

    @Test
    void aRequestWithoutAnOriginPassesUnchanged() {
        HttpHeaders headers = forwarded(MockServerHttpRequest.get("/api/v1/ws").header("Upgrade", "websocket").build());

        assertThat(headers.getFirst("Upgrade")).isEqualTo("websocket");
    }
}
