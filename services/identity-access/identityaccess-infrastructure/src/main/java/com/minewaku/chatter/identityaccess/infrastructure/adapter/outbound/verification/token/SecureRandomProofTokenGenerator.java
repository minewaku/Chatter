package com.minewaku.chatter.identityaccess.infrastructure.adapter.outbound.verification.token;

import com.minewaku.chatter.identityaccess.emailverification.internal.port.ProofTokenGenerator;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.stereotype.Component;

/**
 * 256 random bits per token, URL-safe. Not the UUIDv7 generator: within one millisecond that only adds 1 to the
 * previous value, so the holder of one token could derive the next person's.
 */
@Component
public class SecureRandomProofTokenGenerator implements ProofTokenGenerator {

    private static final int TOKEN_BYTES = 32;

    private final SecureRandom random = new SecureRandom();

    @Override
    public String generate() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
