package com.minewaku.chatter.message.message.api.command;

import com.minewaku.chatter.message.shared.handler.UseCaseHandler;

/** Handles the upload ledger rows that are due: deletes unneeded files, keeps referenced ones. Run on a schedule. */
public interface SweepAttachmentUploadsUseCase
        extends UseCaseHandler<SweepAttachmentUploadsUseCase.Command, SweepAttachmentUploadsUseCase.Result> {

    record Command() {}

    /**
     * {@code deleted}: files removed. {@code kept}: rows dropped because a message references the file.
     * {@code failed}: rows postponed after an error.
     */
    record Result(int deleted, int kept, int failed) {}
}
