package com.minewaku.chatter.message.presentation.guild.dto;

import java.time.Instant;
import java.util.Map;

/** Send {@code method} to {@code uploadUrl} with exactly {@code headers}, then commit {@code imageId}. */
public record IconUploadResponse(
        String imageId,
        String uploadUrl,
        String method,
        Map<String, String> headers,
        Map<String, String> fields,
        Instant expiresAt) {}
