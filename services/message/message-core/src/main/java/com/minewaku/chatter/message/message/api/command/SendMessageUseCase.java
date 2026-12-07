package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;
import java.util.List;

/**
 * Sends a message, with the completed uploads it names as attachments. {@code replyTo} is null unless the message
 * answers another one. {@code nonce} is the client's id for this send: required when attachments are sent, optional
 * otherwise; a repeat with the same nonce gives the same message.
 */
public interface SendMessageUseCase extends UseCaseHandler<SendMessageUseCase.Command, SendMessageUseCase.Result> {

    record Command(
            long userId, long channelId, String content, Long replyTo, List<String> attachmentIds, String nonce) {}

    /** {@code repeated} is true when an earlier request with the same nonce had already sent this message. */
    record Result(long messageId, boolean repeated) {}
}
