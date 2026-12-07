package com.minewaku.chatter.message.presentation.guild.dto;

/** The file about to be uploaded: {@code image/jpeg}, {@code image/png} or {@code image/webp}, and its length. */
public record IconUploadRequest(String contentType, Long size) {}
