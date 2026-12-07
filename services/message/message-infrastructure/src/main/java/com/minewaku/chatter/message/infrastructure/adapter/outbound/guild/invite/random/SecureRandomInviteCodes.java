package com.minewaku.chatter.message.infrastructure.adapter.outbound.guild.invite.random;

import com.minewaku.chatter.message.guild.internal.model.InviteCode;
import com.minewaku.chatter.message.guild.internal.port.InviteCodeGenerator;
import java.security.SecureRandom;
import org.springframework.stereotype.Component;

/** 8 characters of a 31-letter alphabet: about 8.5 × 10^11 codes, drawn from {@link SecureRandom}. */
@Component
public class SecureRandomInviteCodes implements InviteCodeGenerator {

    private final SecureRandom random = new SecureRandom();

    @Override
    public InviteCode next() {
        char[] code = new char[InviteCode.LENGTH];
        for (int i = 0; i < code.length; i++) {
            code[i] = InviteCode.ALPHABET.charAt(random.nextInt(InviteCode.ALPHABET.length()));
        }
        return InviteCode.of(new String(code));
    }
}
