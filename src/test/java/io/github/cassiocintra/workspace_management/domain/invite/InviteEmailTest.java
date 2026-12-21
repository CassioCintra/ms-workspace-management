package io.github.cassiocintra.workspace_management.domain.invite;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class InviteEmailTest {

    private final Instant now = Instant.parse("2026-12-21T12:00:00Z");

    private InviteEmail queued() {
        return InviteEmail.queued(UUID.randomUUID(), UUID.randomUUID(), "Ana Lima", now);
    }

    @Test
    void shouldBeDueRightAwayWhenQueued() {
        var email = queued();

        assertThat(email.getStatus()).isEqualTo(InviteEmailStatus.SENDING);
        assertThat(email.getAttempts()).isZero();
        assertThat(email.getNextAttemptAt()).isEqualTo(now);
    }

    @Test
    void shouldTryFiveTimesInAboutAnHourAndTwentyMinutes() {
        var email = queued();
        var waits = new ArrayList<Duration>();
        for (var attempt = 1; attempt <= 4; attempt++) {
            email = email.unavailableAt(now);
            assertThat(email.getStatus()).isEqualTo(InviteEmailStatus.SENDING);
            waits.add(Duration.between(now, email.getNextAttemptAt()));
        }

        email = email.unavailableAt(now);

        assertThat(waits).containsExactly(
                Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15), Duration.ofHours(1));
        assertThat(email.getStatus()).isEqualTo(InviteEmailStatus.FAILED);
        assertThat(email.getFailure()).isEqualTo(InviteEmailFailure.UNAVAILABLE);
        assertThat(email.getAttempts()).isEqualTo(5);
    }

    @Test
    void shouldFailAtOnceWhenTheProviderRejectsTheAddress() {
        var email = queued().rejected();

        assertThat(email.getStatus()).isEqualTo(InviteEmailStatus.FAILED);
        assertThat(email.getFailure()).isEqualTo(InviteEmailFailure.REJECTED);
        assertThat(email.getAttempts()).isEqualTo(1);
    }

    @Test
    void shouldForgetThePastFailureWhenSent() {
        var email = queued().unavailableAt(now).sent();

        assertThat(email.getStatus()).isEqualTo(InviteEmailStatus.SENT);
        assertThat(email.getFailure()).isNull();
        assertThat(email.getAttempts()).isEqualTo(2);
    }
}
