package com.minewaku.chatter.identityaccess.user.internal.application.command;

import com.minewaku.chatter.identityaccess.authentication.internal.application.AuthenticationSessionRevocationCoordinator;
import com.minewaku.chatter.identityaccess.emailverification.internal.model.EmailVerification;
import com.minewaku.chatter.identityaccess.emailverification.internal.model.VerificationPurpose;
import com.minewaku.chatter.identityaccess.emailverification.internal.port.repository.EmailVerificationRepository;
import com.minewaku.chatter.identityaccess.shared.exception.DependencyUnavailableException;
import com.minewaku.chatter.identityaccess.shared.port.AttemptLimiter;
import com.minewaku.chatter.identityaccess.shared.throttle.ThrottlePolicies;
import com.minewaku.chatter.identityaccess.user.api.command.ResetPasswordUseCase;
import com.minewaku.chatter.identityaccess.user.internal.application.ReauthenticationGuard;
import com.minewaku.chatter.identityaccess.user.internal.model.Email;
import com.minewaku.chatter.identityaccess.user.internal.model.PlainPassword;
import com.minewaku.chatter.identityaccess.user.internal.model.UserAccount;
import com.minewaku.chatter.identityaccess.user.internal.port.PasswordHasher;
import com.minewaku.chatter.identityaccess.user.internal.port.repository.UserAccountRepository;
import java.time.Clock;
import java.time.Instant;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sets a new password from the token mailed to the account's address. Whoever knew the old password loses everything it
 * gave them: every session ends and an email change they may have started is dropped.
 */
@Service
@RequiredArgsConstructor
public class ResetPasswordService implements ResetPasswordUseCase {

    @NonNull private final EmailVerificationRepository verifications;

    @NonNull private final UserAccountRepository userRepository;

    @NonNull private final PasswordHasher passwordHasher;

    @NonNull private final AuthenticationSessionRevocationCoordinator sessionRevocation;

    @NonNull private final AttemptLimiter attempts;

    @NonNull private final ThrottlePolicies policies;

    @NonNull private final ReauthenticationGuard guard;

    @NonNull private final Clock clock;

    @Override
    @Transactional
    public Result handle(Command command) {
        // checked first, so a password that breaks the rules never uses up the token
        PlainPassword newPassword = new PlainPassword(command.newPassword());
        EmailVerification reset = verifications
                .findByPresentedToken(VerificationPurpose.PASSWORD_RESET, command.token())
                .orElse(null);
        Instant now = clock.instant();
        if (reset == null || reset.isVerified() || reset.isExpired(now)) {
            return new Result(false);
        }
        UserAccount account = userRepository.findById(reset.userId()).orElse(null);
        // the address is compared because a link mailed to an address the account has left proves nothing any more
        if (account == null || !account.isAccessible() || !account.email().equals(reset.email())) {
            return new Result(false);
        }

        account.resetPassword(newPassword, passwordHasher);
        userRepository.save(account);
        verifications.invalidateForUser(VerificationPurpose.EMAIL_CHANGE, account.id());
        sessionRevocation.revokeAllFor(account.id());
        reset.verify(now);
        verifications.save(reset);
        forgetFailedSignIns(account.email());
        guard.forget(account.id().value());
        return new Result(true);
    }

    /** Most people get here after too many wrong guesses; a count that stays only makes them wait a little longer. */
    private void forgetFailedSignIns(Email email) {
        try {
            attempts.clear(policies.signIn(), email.value());
        } catch (DependencyUnavailableException ignored) {
            // the count expires with its window
        }
    }
}
