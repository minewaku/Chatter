package com.minewaku.chatter.apigateway.filter;

import com.minewaku.chatter.apigateway.config.RateLimitConfig;
import com.minewaku.chatter.apigateway.model.RateLimitPolicy;
import com.minewaku.chatter.apigateway.service.IRateLimitService;
import com.minewaku.chatter.apigateway.util.HttpClientUtil;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import lombok.extern.log4j.Log4j2;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Log4j2
@Component
public class RequestThrottlingFilter extends AbstractGatewayFilterFactory<RequestThrottlingFilter.Config> {

    private static final String BEARER = "Bearer ";

    private final IRateLimitService rateLimitService;

    private final RateLimitConfig rateLimitConfig;
    private final HttpClientUtil httpClientUtil;
    private final ReactiveJwtDecoder jwtDecoder;

    public RequestThrottlingFilter(IRateLimitService rateLimitService, RateLimitConfig rateLimitConfig, HttpClientUtil httpClientUtil, ReactiveJwtDecoder jwtDecoder) {

        super(Config.class);
        this.rateLimitService = rateLimitService;
        this.rateLimitConfig = rateLimitConfig;
        this.httpClientUtil = httpClientUtil;
        this.jwtDecoder = jwtDecoder;
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            String path = exchange.getRequest().getURI().getPath();
            log.info("Incoming request: {}", config.toString());

            RateLimitPolicy matchedRule = rateLimitConfig.getRules().stream().filter(rule -> rule.pathMatches(path)).findFirst().orElse(null);

            if (matchedRule == null) {
                return chain.filter(exchange);
            }

            Bandwidth limit = matchedRule.getIsGreedyRefill()
                    ? Bandwidth.builder().capacity(matchedRule.getCapacity()).refillGreedy(matchedRule.getRefilltokens(), matchedRule.getPeriod())
                            .initialTokens(matchedRule.getInitialTokens()).build()
                    : Bandwidth.builder().capacity(matchedRule.getCapacity()).refillIntervally(matchedRule.getRefilltokens(), matchedRule.getPeriod())
                            .initialTokens(matchedRule.getInitialTokens()).build();

            return clientKey(exchange.getRequest()).flatMap(client -> {
                // one bucket per rule and client: rules have different limits and must not share a bucket
                String key = matchedRule.getPathPattern() + "|" + client;
                log.info("Rate limiting key evaluated: {}", key);
                Bucket bucket = rateLimitService.redisBucket(key, limit);

                return Mono.fromCallable(() -> bucket.tryConsumeAndReturnRemaining(1)).subscribeOn(Schedulers.boundedElastic()).flatMap(probe -> {
                    if (probe.isConsumed()) {
                        return chain.filter(exchange);
                    } else {
                        log.warn("Rate limit exceeded for key: {}", key);
                        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
                        exchange.getResponse().getHeaders().add("Retry-After", String.valueOf(matchedRule.getPeriod().getSeconds()));
                        return exchange.getResponse().setComplete();
                    }
                });
            });
        };
    }

    /**
     * The user of a valid access token, otherwise the client address. A missing, expired or forged token only means the
     * request is counted by address; whether it is allowed is up to the service behind the gateway.
     */
    private Mono<String> clientKey(ServerHttpRequest request) {
        String authorization = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        Mono<String> user = Mono.justOrEmpty(authorization).filter(value -> value.regionMatches(true, 0, BEARER, 0, BEARER.length()))
                .flatMap(value -> jwtDecoder.decode(value.substring(BEARER.length()).trim())).mapNotNull(Jwt::getSubject).map(subject -> "user:" + subject)
                .onErrorResume(error -> Mono.empty());

        return user.switchIfEmpty(Mono.fromSupplier(() -> "ip:" + httpClientUtil.getClientIP(request)));
    }

    public static class Config {
    }
}
