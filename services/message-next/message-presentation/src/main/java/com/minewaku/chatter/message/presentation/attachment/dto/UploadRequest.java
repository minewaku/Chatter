package com.minewaku.chatter.message.presentation.attachment.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** The files the client is about to upload. Names, types and sizes are checked by the core. */
public record UploadRequest(@NotEmpty List<@Valid @NotNull File> files) {

    public record File(@NotNull String fileName, @NotNull String contentType, @NotNull Long size) {}
}
