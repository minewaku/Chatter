package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;
import java.time.Instant;
import java.util.Map;

/**
 * Issues a ticket to upload a new guild icon straight to storage; owner only (research R18). The icon changes only when
 * the upload is committed.
 */
public interface RequestGuildIconUploadUseCase
        extends UseCaseHandler<RequestGuildIconUploadUseCase.Command, RequestGuildIconUploadUseCase.Result> {

    /** {@code contentType} and {@code size} describe the file about to be sent. */
    record Command(long userId, long guildId, String contentType, long size) {}

    /** Send {@code method} to {@code uploadUrl} with exactly {@code headers}; then commit {@code imageId}. */
    record Result(
            String imageId,
            String uploadUrl,
            String method,
            Map<String, String> headers,
            Map<String, String> fields,
            Instant expiresAt) {}
}
