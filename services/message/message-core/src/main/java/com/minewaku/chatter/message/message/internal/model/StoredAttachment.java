package com.minewaku.chatter.message.message.internal.model;

import com.minewaku.chatter.message.shared.model.ChannelId;
import java.util.Objects;

/**
 * Where a file lives, as core names it: the channel and the attachment id. Only the storage adapter turns this into a
 * bucket key, so core never sees a path.
 */
public record StoredAttachment(ChannelId channelId, AttachmentId attachmentId) {

    public StoredAttachment {
        Objects.requireNonNull(channelId, "channel id must not be null");
        Objects.requireNonNull(attachmentId, "attachment id must not be null");
    }
}
