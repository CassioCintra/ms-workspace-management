package io.github.cassiocintra.workspace_management.domain.invite;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class InviteTest {

    private static final Instant EXPIRES_AT = Instant.parse("2026-12-19T10:00:00Z");

    @ParameterizedTest
    @CsvSource({
            "PENDING,  -1, PENDING",
            "PENDING,   1, EXPIRED",
            "ACCEPTED,  1, ACCEPTED",
            "REVOKED,   1, REVOKED"
    })
    void shouldExpireOnlyPendingInvitesPastExpiration(InviteStatus stored, long secondsAfterExpiration, InviteStatus expected) {
        Invite invite = Invite.builder().status(stored).expiresAt(EXPIRES_AT).build();

        assertThat(invite.statusAt(EXPIRES_AT.plusSeconds(secondsAfterExpiration))).isEqualTo(expected);
    }
}
