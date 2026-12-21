package io.github.cassiocintra.workspace_management.domain.invite;

import lombok.Builder;
import lombok.Getter;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
@Builder(toBuilder = true)
public class InviteEmail {

    static final List<Duration> RETRY_DELAYS = List.of(
            Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15), Duration.ofHours(1));

    private UUID inviteId;
    private UUID workspaceId;
    private String inviterName;
    private InviteEmailStatus status;
    private InviteEmailFailure failure;
    private int attempts;
    private Instant nextAttemptAt;
    private String correlator;

    public static InviteEmail queued(UUID inviteId, UUID workspaceId, String inviterName, Instant now) {
        return queued(inviteId, workspaceId, inviterName, now, null);
    }

    public static InviteEmail queued(UUID inviteId, UUID workspaceId, String inviterName, Instant now, String correlator) {
        return InviteEmail.builder()
                .inviteId(inviteId)
                .workspaceId(workspaceId)
                .inviterName(inviterName)
                .status(InviteEmailStatus.SENDING)
                .attempts(0)
                .nextAttemptAt(now)
                .correlator(correlator)
                .build();
    }

    public static InviteEmail alreadySent(UUID inviteId) {
        return InviteEmail.builder().inviteId(inviteId).status(InviteEmailStatus.SENT).build();
    }

    public InviteEmail sent() {
        return toBuilder().status(InviteEmailStatus.SENT).failure(null).attempts(attempts + 1).build();
    }

    public InviteEmail rejected() {
        return toBuilder().status(InviteEmailStatus.FAILED).failure(InviteEmailFailure.REJECTED)
                .attempts(attempts + 1).build();
    }

    public InviteEmail unavailableAt(Instant now) {
        var tried = attempts + 1;
        if (tried > RETRY_DELAYS.size()) {
            return toBuilder().status(InviteEmailStatus.FAILED).failure(InviteEmailFailure.UNAVAILABLE)
                    .attempts(tried).build();
        }
        return toBuilder().attempts(tried).nextAttemptAt(now.plus(RETRY_DELAYS.get(tried - 1))).build();
    }
}
