package com.minewaku.chatter.message.shared.exception;

/**
 * A value that came from a client broke a rule. {@code field} is the request field, {@code rule} a stable name such as
 * {@code guild_name_length}, and the message states the real limits. It never contains the submitted value.
 */
public class InvalidValueException extends IllegalArgumentException {

    private final String field;
    private final String rule;

    public InvalidValueException(String field, String rule, String message) {
        super(message);
        this.field = field;
        this.rule = rule;
    }

    public String field() {
        return field;
    }

    public String rule() {
        return rule;
    }
}
