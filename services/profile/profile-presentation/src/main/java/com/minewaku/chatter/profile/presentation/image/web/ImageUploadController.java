package com.minewaku.chatter.profile.presentation.image.web;

import com.minewaku.chatter.profile.presentation.image.ImageUrlResolver;
import com.minewaku.chatter.profile.presentation.image.dto.CommitUploadRequest;
import com.minewaku.chatter.profile.presentation.image.dto.CommitUploadResponse;
import com.minewaku.chatter.profile.presentation.image.dto.UploadTicketRequest;
import com.minewaku.chatter.profile.presentation.image.dto.UploadTicketResponse;
import com.minewaku.chatter.profile.presentation.shared.security.AccessPrincipal;
import com.minewaku.chatter.profile.profile.api.command.CommitImageUploadUseCase;
import com.minewaku.chatter.profile.profile.api.command.RemoveImageUseCase;
import com.minewaku.chatter.profile.profile.api.command.RequestImageUploadTicketUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The three steps of an image change, for the caller only (the token's subject; no path or body field can name another
 * user). The file itself never passes through here: the client uploads it straight to the storage with the ticket from
 * {@code upload}, then calls {@code commit} with the ticket's image id; the ticket already knows its slot. Any slot other
 * than {@code avatar} or {@code banner} does not match a route.
 */
@Tag(name = "Profile images")
@RestController
@RequestMapping("/api/v1/profiles/@me/images")
@RequiredArgsConstructor
public class ImageUploadController {

    private final RequestImageUploadTicketUseCase requestUpload;
    private final CommitImageUploadUseCase commitUpload;
    private final RemoveImageUseCase removeImage;
    private final ImageUrlResolver urls;

    @Operation(summary = "Get an upload ticket for the avatar or banner", description = "Step 1 of 3: then PUT the file straight to the ticket's URL, then call commit with the image id.")
    @PostMapping("/{slot:avatar|banner}/upload")
    public UploadTicketResponse upload(
            @AuthenticationPrincipal Jwt jwt, @PathVariable String slot, @Valid @RequestBody UploadTicketRequest request) {
        return UploadTicketResponse.from(requestUpload.handle(new RequestImageUploadTicketUseCase.Command(
                AccessPrincipal.from(jwt).userId(), slotName(slot), request.contentType(), request.sizeBytes())));
    }

    @Operation(summary = "Make an uploaded image the avatar or banner", description = "Step 3 of 3; the ticket already knows its slot.")
    @PostMapping("/commit")
    public CommitUploadResponse commit(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CommitUploadRequest request) {
        var result =
                commitUpload.handle(new CommitImageUploadUseCase.Command(AccessPrincipal.from(jwt).userId(), request.imageId()));
        return CommitUploadResponse.from(result, urls.resolve(result.path()));
    }

    @Operation(summary = "Remove the avatar or banner")
    @DeleteMapping("/{slot:avatar|banner}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable String slot) {
        removeImage.handle(new RemoveImageUseCase.Command(AccessPrincipal.from(jwt).userId(), slotName(slot)));
    }

    private static String slotName(String slot) {
        return slot.toUpperCase(Locale.ROOT);
    }
}
