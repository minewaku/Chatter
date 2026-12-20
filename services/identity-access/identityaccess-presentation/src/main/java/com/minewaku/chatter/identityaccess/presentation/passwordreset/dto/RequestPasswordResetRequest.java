package com.minewaku.chatter.identityaccess.presentation.passwordreset.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RequestPasswordResetRequest(@NotBlank @Email @Size(max = 254) String email) {

    @Override
    public String toString() {
        return "RequestPasswordResetRequest";
    }
}
