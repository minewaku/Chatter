package com.minewaku.chatter.message.presentation.message.dto;

/** One user who reacted; the id is a string, since a 64-bit id does not fit in a JavaScript number. */
public record ReactionUserResponse(String userId) {}
