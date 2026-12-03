package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Removes the files, ledger rows and messages of deleted channels that are due. Run on a schedule. */
public interface PurgeDeletedChannelsUseCase
        extends UseCaseHandler<PurgeDeletedChannelsUseCase.Command, PurgeDeletedChannelsUseCase.Result> {

    record Command() {}

    /** {@code purged}: channels finished. {@code failed}: channels postponed after an error. */
    record Result(int purged, int failed) {}
}
