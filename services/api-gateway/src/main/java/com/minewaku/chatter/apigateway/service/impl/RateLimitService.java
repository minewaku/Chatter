package com.minewaku.chatter.apigateway.service.impl;

import com.minewaku.chatter.apigateway.service.IRateLimitService;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class RateLimitService implements IRateLimitService {

    /** The Redis is shared with other services, which keep their keys apart by prefix. */
    static final String KEY_PREFIX = "api-gateway:rate-limit:";

    @Autowired
    public ProxyManager<String> lettuceBasedProxyManager;

    @Override
    public Supplier<BucketConfiguration> bucketConfiguration(Bandwidth bandwidth) {
        return () -> BucketConfiguration.builder().addLimit(bandwidth).build();
    }

    @Override
    public Bucket redisBucket(String key, Bandwidth bandwidth) {
        Supplier<BucketConfiguration> configurationLazySupplier = bucketConfiguration(bandwidth);
        ProxyManager<String> proxyManager = lettuceBasedProxyManager;
        return proxyManager.builder().build(KEY_PREFIX + key, configurationLazySupplier);
    }
}
