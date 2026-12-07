package com.minewaku.chatter.apigateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * The gateway is the only CORS check: its security chain has already accepted or refused the {@code Origin} before a
 * route runs. The services behind it allow no origin of their own, so a request forwarded with the browser's
 * {@code Origin} would be refused there with 403. Removing the header makes the forwarded request a same-origin one,
 * for HTTP routes and the WebSocket handshake alike, and keeps the services from adding CORS headers of their own.
 */
@Component
public class DropOriginFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!exchange.getRequest().getHeaders().containsKey(HttpHeaders.ORIGIN)) {
            return chain.filter(exchange);
        }
        return chain.filter(exchange.mutate()
                .request(request -> request.headers(headers -> headers.remove(HttpHeaders.ORIGIN)))
                .build());
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
