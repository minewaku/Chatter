package com.minewaku.chatter.message.presentation.message.dto;

import java.util.List;

/** {@code content} null keeps the text; {@code keptAttachmentIds} null keeps every attachment. */
public record EditMessageRequest(String content, List<String> keptAttachmentIds) {}
