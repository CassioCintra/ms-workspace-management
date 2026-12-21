package io.github.cassiocintra.workspace_management.application.service;

import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.application.port.out.EmailPort;
import io.github.cassiocintra.workspace_management.application.port.out.InviteEmailQueue;
import io.github.cassiocintra.workspace_management.application.port.out.InviteRepository;
import io.github.cassiocintra.workspace_management.application.port.out.WorkspaceRepository;
import io.github.cassiocintra.workspace_management.domain.exception.InviteEmailRejectedException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteEmailUnavailableException;
import io.github.cassiocintra.workspace_management.domain.invite.Invite;
import io.github.cassiocintra.workspace_management.domain.invite.InviteEmail;
import io.github.cassiocintra.workspace_management.domain.invite.InviteEmailFailure;
import io.github.cassiocintra.workspace_management.domain.invite.InviteEmailStatus;
import io.github.cassiocintra.workspace_management.domain.invite.InviteStatus;
import io.github.cassiocintra.workspace_management.domain.workspace.Workspace;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InviteEmailServiceTest {

    @Mock private InviteEmailQueue queue;
    @Mock private InviteRepository inviteRepository;
    @Mock private WorkspaceRepository workspaceRepository;
    @Mock private EmailPort emailPort;

    @InjectMocks
    private InviteEmailService service;

    private final UUID workspaceId = UUID.randomUUID();
    private final Invite invite = Invite.builder()
            .id(UUID.randomUUID()).email("bob@example.com").role(WorkspaceRole.EDITOR).token("token-1")
            .status(InviteStatus.PENDING).expiresAt(Instant.now().plusSeconds(3600)).createdAt(Instant.now())
            .build();
    private final InviteEmail queued = InviteEmail.queued(invite.getId(), workspaceId, "Ana Lima", Instant.now());

    private void due(Invite found) {
        when(queue.lockDue(any(), anyInt())).thenReturn(List.of(queued));
        when(inviteRepository.findById(invite.getId())).thenReturn(Optional.of(found));
        when(workspaceRepository.findById(workspaceId)).thenReturn(Optional.of(Workspace.builder()
                .id(workspaceId).name("Acme").slug("acme").ownerId("ana").createdAt(Instant.now()).build()));
    }

    private InviteEmail saved() {
        var captor = ArgumentCaptor.forClass(InviteEmail.class);
        verify(queue).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void shouldSendTheDueEmailInItsWorkspace() {
        due(invite);
        doAnswer(call -> {
            assertThat(TenantContext.getWorkspaceId()).isEqualTo(workspaceId.toString());
            return null;
        }).when(emailPort).sendInvite(invite, "Acme", "Ana Lima");

        assertThat(service.sendDue()).isEqualTo(1);

        assertThat(saved().getStatus()).isEqualTo(InviteEmailStatus.SENT);
        assertThat(TenantContext.getWorkspaceId()).isNull();
    }

    @Test
    void shouldGiveUpAtOnceWhenTheProviderRejects() {
        due(invite);
        doThrow(new InviteEmailRejectedException("SMTP 550", null)).when(emailPort).sendInvite(any(), any(), any());

        service.sendDue();

        assertThat(saved().getFailure()).isEqualTo(InviteEmailFailure.REJECTED);
    }

    @Test
    void shouldTryAgainLaterWhenTheProviderIsUnavailable() {
        due(invite);
        doThrow(new InviteEmailUnavailableException("SMTP 421", null)).when(emailPort).sendInvite(any(), any(), any());

        service.sendDue();

        var next = saved();
        assertThat(next.getStatus()).isEqualTo(InviteEmailStatus.SENDING);
        assertThat(next.getAttempts()).isEqualTo(1);
        assertThat(next.getNextAttemptAt()).isAfter(Instant.now());
    }

    @Test
    void shouldDropTheEmailOfAnInviteThatIsNoLongerPending() {
        due(invite.revoke());

        service.sendDue();

        verify(queue).delete(invite.getId());
        verify(queue, never()).save(any());
        verify(emailPort, never()).sendInvite(any(), any(), any());
    }

    @Test
    void shouldDropTheEmailOfAnExpiredInvite() {
        due(invite.renewUntil(Instant.now().minusSeconds(60)));

        service.sendDue();

        verify(queue).delete(invite.getId());
        verify(emailPort, never()).sendInvite(any(), any(), any());
    }
}
