package com.minewaku.chatter.apigateway.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.support.NotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

class GlobalExceptionHandlerTest {

    @RestController
    static class FailingController {

        @GetMapping("/no-instance")
        String noInstance() {
            throw new NotFoundException("Unable to find instance for IDENTITY-ACCESS");
        }

        @GetMapping("/missing")
        String missing() {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        @GetMapping("/broken")
        String broken() {
            throw new IllegalStateException("secret detail");
        }
    }

    private final WebTestClient client = WebTestClient.bindToController(new FailingController()).controllerAdvice(new GlobalExceptionHandler()).build();

    @Test
    void aServiceWithoutInstancesIsUnavailableAndUnnamed() {
        client.get().uri("/no-instance").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE).expectBody(String.class)
                .value(body -> assertThat(body).doesNotContain("IDENTITY-ACCESS"));
    }

    @Test
    void aStatusCarriedByTheFailureIsKept() {
        client.get().uri("/missing").exchange().expectStatus().isNotFound();
    }

    @Test
    void anythingElseIsAnInternalErrorWithoutDetails() {
        client.get().uri("/broken").exchange().expectStatus().isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR).expectBody(String.class)
                .value(body -> assertThat(body).doesNotContain("secret detail"));
    }
}
