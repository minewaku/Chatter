package com.minewaku.chatter.message.guild.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Deletes the icon files nothing uses any more: expired, refused, replaced, removed, or of a deleted guild. */
public interface SweepGuildIconsUseCase
        extends UseCaseHandler<SweepGuildIconsUseCase.Command, SweepGuildIconsUseCase.Result> {

    record Command() {}

    /** {@code kept}: rows of current icons removed while the file stays. */
    record Result(int deleted, int kept, int failed) {}
}
