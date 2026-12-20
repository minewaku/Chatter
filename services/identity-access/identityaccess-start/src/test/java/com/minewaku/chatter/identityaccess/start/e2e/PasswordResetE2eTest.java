package com.minewaku.chatter.identityaccess.start.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class PasswordResetE2eTest extends E2eSupport {

    private static final String NEW_PASSWORD = "An0ther-pass!";

    private ApiResponse request(String email) {
        return api().post("/auth/password-reset/request", Map.of("email", email));
    }

    private ApiResponse confirm(String token, String newPassword) {
        return api().post("/auth/password-reset/confirm", Map.of("token", token, "newPassword", newPassword));
    }

    private int signInStatus(String email, String password) {
        return api().post("/auth/authenticate", ApiClient.credentials(email, password))
                .status();
    }

    @Test
    void theMailedLinkSetsANewPasswordOnceAndEndsEverySession() {
        String email = registerVerifiedAccount();
        String[] tokens = signIn(email);

        ApiResponse accepted = request(email);
        assertThat(accepted.status()).isEqualTo(202);
        assertThat(accepted.body()).isEmpty();
        assertThat(mail.wasSentTo(email, GATEWAY_URL + "/reset-password?token=")).isTrue();
        String token = mail.latestTokenFor(email).orElseThrow();
        assertThat(redis.keys(KEY_PREFIX + "password-reset:*")).noneMatch(key -> key.contains(token));

        assertThat(confirm(token, "weak").text("code")).isEqualTo("validation_failed");
        assertThat(confirm(token, NEW_PASSWORD).status()).isEqualTo(204);

        assertThat(signInStatus(email, PASSWORD)).isEqualTo(401);
        assertThat(signInStatus(email, NEW_PASSWORD)).isEqualTo(200);
        assertThat(api().get("/sessions", tokens[0]).status()).isEqualTo(401);
        assertThat(api().refresh(tokens[1]).status()).isEqualTo(401);

        ApiResponse again = confirm(token, PASSWORD);
        assertThat(again.status()).isEqualTo(400);
        assertThat(again.text("code")).isEqualTo("invalid_or_expired_token");
    }

    @Test
    void unknownPendingAndLockedAddressesGetTheSameAnswerAndNoMail() {
        String unknown = uniqueEmail();
        String pending = uniqueEmail();
        api().post(
                        "/auth/register",
                        Map.of(
                                "email",
                                pending,
                                "username",
                                uniqueUsername(),
                                "birthday",
                                "1999-01-01",
                                "password",
                                PASSWORD));
        String locked = registerVerifiedAccount();
        lockAccountOf(signIn(locked)[0]);

        for (String email : new String[] {unknown, pending, locked}) {
            int before = mail.countFor(email);
            ApiResponse response = request(email);
            assertThat(response.status()).isEqualTo(202);
            assertThat(response.body()).isEmpty();
            assertThat(mail.countFor(email)).isEqualTo(before);
        }
    }

    @Test
    void aFailedDeliveryIsHidden() {
        String email = registerVerifiedAccount();
        mail.failSending(true);
        try {
            assertThat(request(email).status()).isEqualTo(202);
        } finally {
            mail.failSending(false);
            resetBreakers();
        }
    }

    @Test
    void aVerificationTokenIsNotAResetToken() {
        String email = registerVerifiedAccount();
        String verificationToken = mail.latestTokenFor(email).orElseThrow();

        assertThat(confirm(verificationToken, NEW_PASSWORD).status()).isEqualTo(400);
        assertThat(signInStatus(email, PASSWORD)).isEqualTo(200);
    }
}
