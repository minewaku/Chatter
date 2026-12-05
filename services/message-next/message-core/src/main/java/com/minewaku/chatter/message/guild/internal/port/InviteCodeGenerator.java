package com.minewaku.chatter.message.guild.internal.port;

import com.minewaku.chatter.message.guild.internal.model.InviteCode;

/** Random invite codes from {@link InviteCode#ALPHABET}, from a secure source: a code is what lets people in. */
public interface InviteCodeGenerator {

    InviteCode next();
}
