package com.minewaku.chatter.identityaccess.user.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minewaku.chatter.identityaccess.authentication.internal.application.AuthenticationSessionRevocationCoordinator;
import com.minewaku.chatter.identityaccess.authentication.internal.port.repository.AuthenticationSessionRepository;
import com.minewaku.chatter.identityaccess.emailverification.internal.application.EmailVerificationIssuer;
import com.minewaku.chatter.identityaccess.emailverification.internal.application.EmailVerificationTestFakes;
import com.minewaku.chatter.identityaccess.emailverification.internal.model.EmailVerification;
import com.minewaku.chatter.identityaccess.emailverification.internal.model.VerificationPurpose;
import com.minewaku.chatter.identityaccess.shared.exception.MailDeliveryException;
import com.minewaku.chatter.identityaccess.shared.exception.TooManyAttemptsException;
import com.minewaku.chatter.identityaccess.shared.throttle.InMemoryAttemptLimiter;
import com.minewaku.chatter.identityaccess.shared.throttle.TestPolicies;
import com.minewaku.chatter.identityaccess.shared.throttle.ThrottlePolicies;
import com.minewaku.chatter.identityaccess.user.api.command.ChangePasswordUseCase;
import com.minewaku.chatter.identityaccess.user.api.command.RequestPasswordResetUseCase;
import com.minewaku.chatter.identityaccess.user.api.command.ResetPasswordUseCase;
import com.minewaku.chatter.identityaccess.user.api.exception.InvalidCredentialsException;
import com.minewaku.chatter.identityaccess.user.internal.application.command.ChangePasswordService;
import com.minewaku.chatter.identityaccess.user.internal.application.command.RequestPasswordResetService;
import com.minewaku.chatter.identityaccess.user.internal.application.command.ResetPasswordService;
import com.minewaku.chatter.identityaccess.user.internal.model.AccountStatus;
import com.minewaku.chatter.identityaccess.user.internal.model.Birthday;
import com.minewaku.chatter.identityaccess.user.internal.model.Email;
import com.minewaku.chatter.identityaccess.user.internal.model.PlainPassword;
import com.minewaku.chatter.identityaccess.user.internal.model.UserAccount;
import com.minewaku.chatter.identityaccess.user.internal.model.UserId;
import com.minewaku.chatter.identityaccess.user.internal.model.Username;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class PasswordResetApplicationServiceTest {

    private static final String EMAIL = "person@example.com";
    private static final String OLD = "Password1!";
    private static final String NEW = "NewPassword2@";
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

    private final UserAccountTestFakes.DeterministicPasswordHasher hasher =
            new UserAccountTestFakes.DeterministicPasswordHasher();
    private final UserAccountTestFakes.InMemoryRepository accounts = new UserAccountTestFakes.InMemoryRepository();
    private final EmailVerificationTestFakes.Repository proofs = new EmailVerificationTestFakes.Repository();
    private final UserAccountTestFakes.RecordingPasswordResetNotifier notifier =
            new UserAccountTestFakes.RecordingPasswordResetNotifier();
    private final InMemoryAttemptLimiter limiter = new InMemoryAttemptLimiter();
    private final ThrottlePolicies policies = TestPolicies.defaults();
    private final List<Object> revokedUsers = new ArrayList<>();
    private Instant now = START;
    private RequestPasswordResetService request;
    private ResetPasswordService reset;
    private ChangePasswordService change;

    @BeforeEach
    void setUp() {
        Clock clock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now;
            }
        };
        AuthenticationSessionRepository sessions = (AuthenticationSessionRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[] {AuthenticationSessionRepository.class},
                (proxy, method, args) -> {
                    assertEquals("revokeAllByUserId", method.getName());
                    revokedUsers.add(args[0]);
                    return 1;
                });
        var revocation = new AuthenticationSessionRevocationCoordinator(sessions, clock);
        var issuer = new EmailVerificationIssuer(clock, new UserAccountTestFakes.SequentialTokenGenerator(), proofs);
        request = new RequestPasswordResetService(accounts, issuer, notifier, limiter, policies);
        var guard = new ReauthenticationGuard(limiter, policies);
        reset = new ResetPasswordService(proofs, accounts, hasher, revocation, limiter, policies, guard, clock);
        change = new ChangePasswordService(accounts, hasher, proofs, revocation, guard);
        accounts.add(account(AccountStatus.ACTIVE));
    }

    private UserAccount account(AccountStatus status) {
        return UserAccount.reconstitute(
                new UserId(42),
                new Email(EMAIL),
                new Username("person_42"),
                new Birthday(LocalDate.of(1990, 1, 1)),
                status,
                null,
                hasher.hash(new PlainPassword(OLD)),
                START,
                START,
                0L);
    }

    private String askForToken() {
        limiter.expire();
        request.handle(new RequestPasswordResetUseCase.Command(EMAIL));
        return notifier.deliveries.getLast().token();
    }

    private boolean confirm(String token) {
        return reset.handle(new ResetPasswordUseCase.Command(token, NEW)).reset();
    }

    private boolean passwordIs(String password) {
        return hasher.matches(
                new PlainPassword(password),
                accounts.findById(new UserId(42)).orElseThrow().passwordHash());
    }

    @Test
    void the_mailed_token_sets_the_password_once_and_ends_every_session() {
        String token = askForToken();

        assertEquals(new Email(EMAIL), notifier.deliveries.getLast().email());
        assertEquals(START.plus(Duration.ofHours(1)), notifier.deliveries.getLast().expiresAt());
        assertTrue(passwordIs(OLD));

        assertTrue(confirm(token));
        assertTrue(passwordIs(NEW));
        assertEquals(List.of(new UserId(42)), revokedUsers);

        assertFalse(confirm(token));
        assertEquals(1, revokedUsers.size());
    }

    @Test
    void an_unknown_address_is_accepted_and_mails_nothing() {
        request.handle(new RequestPasswordResetUseCase.Command("nobody@example.com"));

        assertTrue(notifier.deliveries.isEmpty());
        assertTrue(proofs.records.isEmpty());
    }

    @ParameterizedTest
    @EnumSource(value = AccountStatus.class, names = "ACTIVE", mode = EnumSource.Mode.EXCLUDE)
    void an_account_that_is_not_active_neither_gets_a_mail_nor_can_use_one_it_already_has(AccountStatus status) {
        String token = askForToken();
        accounts.add(account(status));
        limiter.expire();

        request.handle(new RequestPasswordResetUseCase.Command(EMAIL));

        assertEquals(1, notifier.deliveries.size());
        assertFalse(confirm(token));
        assertTrue(passwordIs(OLD));
    }

    @Test
    void a_failed_delivery_is_accepted_like_any_other_request() {
        notifier.failure = new MailDeliveryException();

        request.handle(new RequestPasswordResetUseCase.Command(EMAIL));

        assertTrue(notifier.deliveries.isEmpty());
    }

    @Test
    void requests_are_limited_per_address_whether_or_not_it_has_an_account() {
        for (String email : List.of(EMAIL, "nobody@example.com")) {
            var command = new RequestPasswordResetUseCase.Command(email);
            request.handle(command);
            assertThrows(TooManyAttemptsException.class, () -> request.handle(command));
            for (int i = 0; i < 4; i++) {
                limiter.expireOnly(policies.passwordResetGap(), email);
                request.handle(command);
            }
            limiter.expireOnly(policies.passwordResetGap(), email);
            assertThrows(TooManyAttemptsException.class, () -> request.handle(command));
        }
    }

    @Test
    void the_token_dies_after_an_hour_or_when_a_newer_one_is_issued() {
        String first = askForToken();
        String second = askForToken();
        assertFalse(confirm(first));

        now = START.plus(Duration.ofHours(1));
        assertFalse(confirm(second));
        assertTrue(passwordIs(OLD));
    }

    @Test
    void a_weak_password_is_refused_and_leaves_the_token_usable() {
        String token = askForToken();

        assertThrows(
                IllegalArgumentException.class,
                () -> reset.handle(new ResetPasswordUseCase.Command(token, "weak")));

        assertTrue(confirm(token));
    }

    @Test
    void a_token_of_another_purpose_does_not_reset_the_password() {
        for (VerificationPurpose other : List.of(VerificationPurpose.REGISTRATION, VerificationPurpose.EMAIL_CHANGE)) {
            proofs.save(EmailVerification.issue(
                    other,
                    "other-token",
                    new UserId(42),
                    new Email(EMAIL),
                    Clock.fixed(START, ZoneOffset.UTC),
                    Duration.ofHours(24)));
            assertFalse(confirm("other-token"));
        }
    }

    @Test
    void a_link_mailed_to_an_address_the_account_has_left_is_useless() {
        String token = askForToken();
        accounts.findById(new UserId(42)).orElseThrow().applyVerifiedEmail(new Email("new@example.com"));

        assertFalse(confirm(token));
    }

    @Test
    void changing_the_password_drops_an_outstanding_reset_link() {
        String token = askForToken();

        change.handle(new ChangePasswordUseCase.Command(42, OLD, "ThirdPassword3#"));

        assertFalse(confirm(token));
        assertTrue(passwordIs("ThirdPassword3#"));
    }

    @Test
    void a_reset_drops_a_pending_email_change_and_the_failed_sign_in_count() {
        String token = askForToken();
        proofs.save(EmailVerification.issue(
                VerificationPurpose.EMAIL_CHANGE,
                "change-token",
                new UserId(42),
                new Email("intruder@example.com"),
                Clock.fixed(START, ZoneOffset.UTC),
                Duration.ofHours(24)));
        limiter.hit(policies.signIn(), EMAIL);

        assertTrue(confirm(token));

        assertTrue(proofs.outstandingFor(VerificationPurpose.EMAIL_CHANGE, 42).isEmpty());
        assertEquals(0, limiter.count(policies.signIn(), EMAIL));
    }

    @Test
    void after_a_reset_a_person_locked_out_of_confirming_their_password_can_confirm_it_again() {
        for (int i = 0; i < policies.reconfirmation().maxAttempts(); i++) {
            assertThrows(InvalidCredentialsException.class, () -> changeFrom("WrongPassword9!"));
        }
        assertThrows(TooManyAttemptsException.class, () -> changeFrom(OLD));
        // asked for directly: askForToken() would expire the count this test is about
        request.handle(new RequestPasswordResetUseCase.Command(EMAIL));

        assertTrue(confirm(notifier.deliveries.getLast().token()));

        changeFrom(NEW);
        assertTrue(passwordIs("ThirdPassword3#"));
    }

    private void changeFrom(String currentPassword) {
        change.handle(new ChangePasswordUseCase.Command(42, currentPassword, "ThirdPassword3#"));
    }
}
