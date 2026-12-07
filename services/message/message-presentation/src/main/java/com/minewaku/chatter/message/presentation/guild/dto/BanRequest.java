package com.minewaku.chatter.message.presentation.guild.dto;

/** {@code reason} is optional, at most 512 characters. */
public record BanRequest(String reason) {}
