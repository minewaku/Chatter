package com.minewaku.chatter.message.guild.api.exception;

/** Nobody kicks or bans the owner, the owner included. */
public class OwnerProtectedException extends RuntimeException {

    public OwnerProtectedException() {
        super("the owner cannot be kicked or banned");
    }
}
