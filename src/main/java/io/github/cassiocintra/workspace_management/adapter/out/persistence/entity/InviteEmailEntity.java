package io.github.cassiocintra.workspace_management.adapter.out.persistence.entity;

import io.github.cassiocintra.workspace_management.domain.invite.InviteEmail;
import io.github.cassiocintra.workspace_management.domain.invite.InviteEmailFailure;
import io.github.cassiocintra.workspace_management.domain.invite.InviteEmailStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "invite_emails")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InviteEmailEntity {

    @Id
    @Column(name = "invite_id")
    private UUID inviteId;

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "inviter_name")
    private String inviterName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InviteEmailStatus status;

    @Enumerated(EnumType.STRING)
    private InviteEmailFailure failure;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    private String correlator;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static InviteEmailEntity from(InviteEmail email) {
        return InviteEmailEntity.builder()
                .inviteId(email.getInviteId())
                .workspaceId(email.getWorkspaceId())
                .inviterName(email.getInviterName())
                .status(email.getStatus())
                .failure(email.getFailure())
                .attempts(email.getAttempts())
                .nextAttemptAt(email.getNextAttemptAt())
                .correlator(email.getCorrelator())
                .updatedAt(Instant.now())
                .build();
    }

    public InviteEmail toDomain() {
        return InviteEmail.builder()
                .inviteId(inviteId)
                .workspaceId(workspaceId)
                .inviterName(inviterName)
                .status(status)
                .failure(failure)
                .attempts(attempts)
                .nextAttemptAt(nextAttemptAt)
                .correlator(correlator)
                .build();
    }
}
