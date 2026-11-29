package com.minewaku.chatter.apigateway.util;

import java.net.InetSocketAddress;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Component;

/**
 * Finds the address a request comes from. A forwarding header is client input unless a proxy we run wrote it, so it is
 * read only when the connection comes from one of the trusted proxies.
 */
@Component
public class HttpClientUtil {

    private final List<IpAddressMatcher> trustedProxies;
    private final String clientIpHeader;

    public HttpClientUtil(@Value("${app.client-ip.trusted-proxies:}") String[] trustedProxies, @Value("${app.client-ip.header:CF-Connecting-IP}") String clientIpHeader) {
        this.trustedProxies = Arrays.stream(trustedProxies).map(String::trim).filter(proxy -> !proxy.isEmpty()).map(IpAddressMatcher::new).toList();
        this.clientIpHeader = clientIpHeader;
    }

    public String getClientIP(ServerHttpRequest request) {
        InetSocketAddress remote = request.getRemoteAddress();
        if (remote == null || remote.getAddress() == null) {
            return "unknown";
        }

        String peer = remote.getAddress().getHostAddress();
        if (trustedProxies.stream().noneMatch(proxy -> proxy.matches(peer))) {
            return peer;
        }

        String forwarded = request.getHeaders().getFirst(clientIpHeader);
        if (forwarded == null || forwarded.isBlank()) {
            return peer;
        }
        // in a list such as X-Forwarded-For only the last entry was added by the trusted proxy
        return forwarded.substring(forwarded.lastIndexOf(',') + 1).trim();
    }
}
