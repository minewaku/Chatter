package com.minewaku.chatter.message.presentation.attachment.scheduling;

import com.minewaku.chatter.message.message.api.command.PurgeDeletedChannelsUseCase;
import com.minewaku.chatter.message.message.api.command.SweepAttachmentUploadsUseCase;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the upload sweep and the channel purge on a schedule. Every exception is caught and logged so one failure never
 * stops the schedule.
 */
@Component
@RequiredArgsConstructor
public class AttachmentMaintenanceScheduler {

    private static final Logger log = LoggerFactory.getLogger(AttachmentMaintenanceScheduler.class);

    private final SweepAttachmentUploadsUseCase sweep;
    private final PurgeDeletedChannelsUseCase purge;

    @Scheduled(
            fixedDelayString = "${message.attachments.sweep.interval:PT1M}",
            initialDelayString = "${message.attachments.sweep.interval:PT1M}")
    public void sweepUploads() {
        try {
            var result = sweep.handle(new SweepAttachmentUploadsUseCase.Command());
            if (result.deleted() + result.kept() + result.failed() > 0) {
                log.info(
                        "attachment sweep deleted={} kept={} failed={}",
                        result.deleted(),
                        result.kept(),
                        result.failed());
            }
        } catch (Exception e) {
            log.error("attachment sweep failed", e);
        }
    }

    @Scheduled(
            fixedDelayString = "${message.attachments.sweep.interval:PT1M}",
            initialDelayString = "${message.attachments.sweep.interval:PT1M}")
    public void purgeDeletedChannels() {
        try {
            var result = purge.handle(new PurgeDeletedChannelsUseCase.Command());
            if (result.purged() + result.failed() > 0) {
                log.info("channel purge purged={} failed={}", result.purged(), result.failed());
            }
        } catch (Exception e) {
            log.error("channel purge failed", e);
        }
    }
}
