package com.minewaku.chatter.message.guild.api.exception;

/** The owner leaves only after transferring ownership, or deletes the guild (research R14). */
public class OwnerCannotLeaveException extends RuntimeException {

    public OwnerCannotLeaveException() {
        super("the owner cannot leave the guild");
    }
}
