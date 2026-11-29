package com.minewaku.chatter.apigateway.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minewaku.chatter.apigateway.config.RateLimitConfig;
import com.minewaku.chatter.apigateway.model.RateLimitPolicy;
import com.minewaku.chatter.apigateway.service.IRateLimitService;
import com.minewaku.chatter.apigateway.util.HttpClientUtil;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import reactor.core.publisher.Mono;

class RequestThrottlingFilterTest {

    private static final String PATTERN = "/api/v*/users/**";

    private final IRateLimitService rateLimitService = mock(IRateLimitService.class);
    private final ReactiveJwtDecoder jwtDecoder = mock(ReactiveJwtDecoder.class);

    /** Runs one request through the filter and returns the key of the bucket it was counted in. */
    private String bucketKeyFor(String authorization) {
        RateLimitPolicy rule = new RateLimitPolicy();
        rule.setPathPattern(PATTERN);
        RateLimitConfig config = new RateLimitConfig();
        config.setRules(List.of(rule));
        Bucket bucket = Bucket.builder().addLimit(Bandwidth.builder().capacity(1).refillGreedy(1, java.time.Duration.ofMinutes(1)).build()).build();
        when(rateLimitService.redisBucket(any(), any())).thenReturn(bucket);

        MockServerHttpRequest.BaseBuilder<?> request = MockServerHttpRequest.get("/api/v1/users/@me").remoteAddress(new InetSocketAddress("203.0.113.7", 4000));
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        var filter = new RequestThrottlingFilter(rateLimitService, config, new HttpClientUtil(new String[0], "CF-Connecting-IP"), jwtDecoder);
        filter.apply(new RequestThrottlingFilter.Config()).filter(MockServerWebExchange.from(request.build()), exchange -> Mono.empty()).block();

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(rateLimitService).redisBucket(key.capture(), any());
        return key.getValue();
    }

    @Test
    void aValidTokenIsCountedByUser() {
        Jwt jwt = Jwt.withTokenValue("good").header("alg", "RS256").subject("42").expiresAt(Instant.now().plusSeconds(60)).build();
        when(jwtDecoder.decode("good")).thenReturn(Mono.just(jwt));

        assertThat(bucketKeyFor("Bearer good")).isEqualTo(PATTERN + "|user:42");
    }

    @Test
    void anUnusableTokenIsCountedByAddress() {
        when(jwtDecoder.decode("expired")).thenReturn(Mono.error(new BadJwtException("expired")));

        assertThat(bucketKeyFor("Bearer expired")).isEqualTo(PATTERN + "|ip:203.0.113.7");
    }

    @Test
    void noTokenIsCountedByAddress() {
        assertThat(bucketKeyFor(null)).isEqualTo(PATTERN + "|ip:203.0.113.7");
    }
}
