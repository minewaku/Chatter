package com.minewaku.chatter.message.message.api.exception;

/** No message has this id in this channel. */
public class MessageNotFoundException extends RuntimeException {

    public MessageNotFoundException() {
        super("message not found");
    }
}
