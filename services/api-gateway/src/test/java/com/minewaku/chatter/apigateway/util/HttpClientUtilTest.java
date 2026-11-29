package com.minewaku.chatter.apigateway.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;

class HttpClientUtilTest {

    private static MockServerHttpRequest from(String peer, String header, String value) {
        return MockServerHttpRequest.get("/").remoteAddress(new InetSocketAddress(peer, 4000)).header(header, value).build();
    }

    @Test
    void aForwardingHeaderFromAnUntrustedPeerIsIgnored() {
        var util = new HttpClientUtil(new String[0], "CF-Connecting-IP");

        assertThat(util.getClientIP(from("203.0.113.7", "CF-Connecting-IP", "198.51.100.1"))).isEqualTo("203.0.113.7");
        assertThat(util.getClientIP(from("203.0.113.7", "X-Forwarded-For", "198.51.100.1"))).isEqualTo("203.0.113.7");
    }

    @Test
    void aTrustedProxyNamesTheClient() {
        var util = new HttpClientUtil(new String[] {"10.0.0.0/8"}, "CF-Connecting-IP");

        assertThat(util.getClientIP(from("10.1.2.3", "CF-Connecting-IP", "198.51.100.1"))).isEqualTo("198.51.100.1");
    }

    @Test
    void onlyTheEntryAddedByTheProxyCountsInAList() {
        var util = new HttpClientUtil(new String[] {"10.1.2.3"}, "X-Forwarded-For");

        assertThat(util.getClientIP(from("10.1.2.3", "X-Forwarded-For", "192.0.2.9, 198.51.100.1"))).isEqualTo("198.51.100.1");
    }
}
