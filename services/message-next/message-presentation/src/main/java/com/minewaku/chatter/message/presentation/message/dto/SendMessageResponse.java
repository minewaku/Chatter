package com.minewaku.chatter.message.presentation.message.dto;

/** {@code repeated} is true when an earlier request with the same nonce had already sent the message. */
public record SendMessageResponse(String messageId, boolean repeated) {}
