package com.minewaku.chatter.identityaccess.user.internal.application.command;

import com.minewaku.chatter.identityaccess.emailverification.internal.application.EmailVerificationIssuer;
import com.minewaku.chatter.identityaccess.emailverification.internal.model.EmailVerification;
import com.minewaku.chatter.identityaccess.emailverification.internal.model.VerificationPurpose;
import com.minewaku.chatter.identityaccess.shared.exception.MailDeliveryException;
import com.minewaku.chatter.identityaccess.shared.exception.TooManyAttemptsException;
import com.minewaku.chatter.identityaccess.shared.port.AttemptLimiter;
import com.minewaku.chatter.identityaccess.shared.throttle.AttemptOutcome;
import com.minewaku.chatter.identityaccess.shared.throttle.AttemptPolicy;
import com.minewaku.chatter.identityaccess.shared.throttle.ThrottlePolicies;
import com.minewaku.chatter.identityaccess.user.api.command.RequestPasswordResetUseCase;
import com.minewaku.chatter.identityaccess.user.internal.model.Email;
import com.minewaku.chatter.identityaccess.user.internal.model.UserAccount;
import com.minewaku.chatter.identityaccess.user.internal.port.PasswordResetNotifier;
import com.minewaku.chatter.identityaccess.user.internal.port.repository.UserAccountRepository;
import java.time.Duration;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Mails a reset link to the owner of an active account. The answer is the same for every well-formed address, and a
 * failed delivery is hidden, because only an address with an account could ever report one.
 */
@Service
@RequiredArgsConstructor
public class RequestPasswordResetService implements RequestPasswordResetUseCase {

    /** Shorter than the other mailed links: this one gives access to the account. */
    public static final Duration LIFETIME = Duration.ofHours(1);

    @NonNull private final UserAccountRepository userRepository;

    @NonNull private final EmailVerificationIssuer issuer;

    @NonNull private final PasswordResetNotifier notifier;

    @NonNull private final AttemptLimiter attempts;

    @NonNull private final ThrottlePolicies policies;

    @Override
    public Accepted handle(Command command) {
        Email email = new Email(command.email());
        // Counted whether or not the address has an account, so a refusal reveals nothing. The gap is checked first: a
        // request it refuses never uses up the hourly allowance.
        refuseIfOver(policies.passwordResetGap(), email);
        refuseIfOver(policies.passwordResetHourly(), email);
        userRepository.findByEmail(email).filter(UserAccount::isAccessible).ifPresent(this::mailLink);
        return new Accepted();
    }

    private void mailLink(UserAccount account) {
        EmailVerification reset =
                issuer.issue(VerificationPurpose.PASSWORD_RESET, account.id(), account.email(), LIFETIME);
        try {
            notifier.sendPasswordReset(account.email(), reset.rawToken(), reset.expiresAt());
        } catch (MailDeliveryException e) {
            // accepted all the same
        }
    }

    private void refuseIfOver(AttemptPolicy policy, Email email) {
        AttemptOutcome outcome = attempts.hit(policy, email.value());
        if (!outcome.allowed()) {
            throw new TooManyAttemptsException(outcome.retryAfter());
        }
    }
}
