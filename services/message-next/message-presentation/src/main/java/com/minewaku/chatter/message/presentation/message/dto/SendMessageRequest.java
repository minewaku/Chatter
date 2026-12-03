package com.minewaku.chatter.message.presentation.message.dto;

import java.util.List;

/**
 * {@code replyTo} is a message id as a string, or null. {@code attachmentIds} are completed uploads of the caller in
 * this channel. {@code nonce} is the client's id for this send; required with attachments.
 */
public record SendMessageRequest(String content, String replyTo, List<String> attachmentIds, String nonce) {}
