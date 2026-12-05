package com.minewaku.chatter.message.guild.api.exception;

/** No invite has this code (any more). */
public class InviteNotFoundException extends RuntimeException {

    public InviteNotFoundException() {
        super("invite not found");
    }
}
