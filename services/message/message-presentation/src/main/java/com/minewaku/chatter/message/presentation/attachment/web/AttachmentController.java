package com.minewaku.chatter.message.presentation.attachment.web;

import com.minewaku.chatter.message.message.api.command.CompleteAttachmentUploadUseCase;
import com.minewaku.chatter.message.message.api.command.RequestAttachmentUploadsUseCase;
import com.minewaku.chatter.message.presentation.attachment.dto.CompleteResponse;
import com.minewaku.chatter.message.presentation.attachment.dto.UploadRequest;
import com.minewaku.chatter.message.presentation.attachment.dto.UploadResponse;
import com.minewaku.chatter.message.presentation.shared.error.PathIds;
import com.minewaku.chatter.message.presentation.shared.security.AccessPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Steps 1 and 3 of an attachment upload (spec 015 research R4). The file itself never passes through here: the client
 * uploads it straight to the storage between the two calls, and later names the attachment id in a message.
 */
@RestController
@RequiredArgsConstructor
public class AttachmentController {

    private final RequestAttachmentUploadsUseCase requestUploads;
    private final CompleteAttachmentUploadUseCase completeUpload;

    @PostMapping("/api/v1/channels/{channelId}/attachments")
    public UploadResponse upload(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String channelId,
            @Valid @RequestBody UploadRequest request) {
        var files = request.files().stream()
                .map(file -> new RequestAttachmentUploadsUseCase.FileToUpload(
                        file.fileName(), file.contentType(), file.size()))
                .toList();
        return UploadResponse.from(requestUploads.handle(new RequestAttachmentUploadsUseCase.Command(
                AccessPrincipal.from(jwt).userId(), PathIds.positive(channelId, "channelId"), files)));
    }

    @PostMapping("/api/v1/attachments/{attachmentId}/complete")
    public CompleteResponse complete(@AuthenticationPrincipal Jwt jwt, @PathVariable String attachmentId) {
        return CompleteResponse.from(completeUpload.handle(
                new CompleteAttachmentUploadUseCase.Command(AccessPrincipal.from(jwt).userId(), attachmentId)));
    }
}
