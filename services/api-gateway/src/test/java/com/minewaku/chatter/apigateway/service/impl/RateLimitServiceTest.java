package com.minewaku.chatter.apigateway.service.impl;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.bucket4j.distributed.proxy.RemoteBucketBuilder;
import java.time.Duration;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class RateLimitServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void bucketsAreKeptUnderTheGatewaysOwnPrefix() {
        ProxyManager<String> proxyManager = mock(ProxyManager.class);
        RemoteBucketBuilder<String> builder = mock(RemoteBucketBuilder.class);
        when(proxyManager.builder()).thenReturn(builder);
        RateLimitService service = new RateLimitService();
        service.lettuceBasedProxyManager = proxyManager;

        service.redisBucket("rule|user:42", Bandwidth.builder().capacity(1).refillGreedy(1, Duration.ofSeconds(1)).build());

        verify(builder).build(eq("api-gateway:rate-limit:rule|user:42"), any(Supplier.class));
    }
}
