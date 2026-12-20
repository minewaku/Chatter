package com.minewaku.chatter.identityaccess.infrastructure.adapter.outbound.verification.token;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SecureRandomProofTokenGeneratorTest {

    @Test
    void tokensAre256BitsUrlSafeAndShareNoPrefixWhenMadeTogether() {
        var generator = new SecureRandomProofTokenGenerator();
        Set<String> prefixes = new HashSet<>();

        for (int i = 0; i < 1000; i++) {
            String token = generator.generate();
            assertThat(token).matches("[A-Za-z0-9_-]{43}");
            prefixes.add(token.substring(0, 12));
        }

        assertThat(prefixes).hasSize(1000);
    }
}
