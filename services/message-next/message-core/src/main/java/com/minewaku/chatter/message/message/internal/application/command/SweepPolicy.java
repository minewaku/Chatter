package com.minewaku.chatter.message.message.internal.application.command;

import java.time.Duration;

/** How one sweep run behaves: how many rows it handles at most, and how long a failed row waits before its next try. */
public record SweepPolicy(int batchSize, Duration retryDelay) {}
