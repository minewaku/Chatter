package com.minewaku.chatter.identityaccess.user.internal.port;

import com.minewaku.chatter.identityaccess.user.internal.model.Email;
import java.time.Instant;

public interface PasswordResetNotifier {

    /** Sends the reset token to the account's current address. */
    void sendPasswordReset(Email email, String rawToken, Instant expiresAt);
}
