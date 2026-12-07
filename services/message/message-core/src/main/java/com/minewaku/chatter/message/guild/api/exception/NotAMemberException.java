package com.minewaku.chatter.message.guild.api.exception;

/** The user named in the request is not a member of the guild, so ownership cannot go to them. */
public class NotAMemberException extends RuntimeException {

    public NotAMemberException() {
        super("the user is not a member of the guild");
    }
}
