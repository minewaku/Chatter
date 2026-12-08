package com.minewaku.chatter.message.presentation.attachment.web;

import com.minewaku.chatter.message.message.api.command.CompleteAttachmentUploadUseCase;
import com.minewaku.chatter.message.message.api.command.RequestAttachmentUploadsUseCase;
import com.minewaku.chatter.message.presentation.attachment.dto.CompleteResponse;
import com.minewaku.chatter.message.presentation.attachment.dto.UploadRequest;
import com.minewaku.chatter.message.presentation.attachment.dto.UploadResponse;
import com.minewaku.chatter.message.presentation.shared.error.PathIds;
import com.minewaku.chatter.message.presentation.shared.security.AccessPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Attachments")
@RestController
@RequiredArgsConstructor
public class AttachmentController {

    private final RequestAttachmentUploadsUseCase requestUploads;
    private final CompleteAttachmentUploadUseCase completeUpload;

    @Operation(summary = "Get an upload ticket for a message attachment", description = "Step 1 of 3: then PUT the file straight to the ticket's URL, then call complete; name the attachment id in a message.")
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

    @Operation(summary = "Mark an attachment upload as complete")
    @PostMapping("/api/v1/attachments/{attachmentId}/complete")
    public CompleteResponse complete(@AuthenticationPrincipal Jwt jwt, @PathVariable String attachmentId) {
        return CompleteResponse.from(completeUpload.handle(
                new CompleteAttachmentUploadUseCase.Command(AccessPrincipal.from(jwt).userId(), attachmentId)));
    }
}
