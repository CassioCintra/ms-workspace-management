package io.github.cassiocintra.workspace_management.application.service;

import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.application.port.in.InviteUseCase.CreateInviteCommand;
import io.github.cassiocintra.workspace_management.application.port.out.EmailPort;
import io.github.cassiocintra.workspace_management.application.port.out.EventPublisher;
import io.github.cassiocintra.workspace_management.application.port.out.InviteRepository;
import io.github.cassiocintra.workspace_management.application.port.out.InviteTokenRepository;
import io.github.cassiocintra.workspace_management.application.port.out.WorkspaceRepository;
import io.github.cassiocintra.workspace_management.domain.event.InviteAction;
import io.github.cassiocintra.workspace_management.domain.exception.InviteAlreadyPendingException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteNotFoundException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteNotPendingException;
import io.github.cassiocintra.workspace_management.domain.exception.WorkspaceNotFoundException;
import io.github.cassiocintra.workspace_management.domain.invite.Invite;
import io.github.cassiocintra.workspace_management.domain.invite.InviteStatus;
import io.github.cassiocintra.workspace_management.domain.workspace.Workspace;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import org.mockito.ArgumentCaptor;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InviteServiceTest {

    @Mock private InviteRepository inviteRepository;
    @Mock private InviteTokenRepository inviteTokenRepository;
    @Mock private WorkspaceRepository workspaceRepository;
    @Mock private EventPublisher eventPublisher;
    @Mock private EmailPort emailPort;

    @InjectMocks
    private InviteService service;

    private final UUID workspaceId = UUID.randomUUID();

    private Workspace workspace() {
        return Workspace.builder()
                .id(workspaceId).name("Acme").slug("acme")
                .ownerId("user-1").createdAt(Instant.now()).build();
    }

    @BeforeEach
    void setUp() {
        TenantContext.setUserId("user-1");
        TenantContext.setUserName("Ana Lima");
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void shouldCreateInviteAndSendEmailAndPublishEvent() {
        when(workspaceRepository.findById(workspaceId)).thenReturn(Optional.of(workspace()));
        when(inviteRepository.findByEmailAndStatus("bob@example.com", InviteStatus.PENDING)).thenReturn(Optional.empty());
        when(inviteRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Invite result = service.createInvite(new CreateInviteCommand(workspaceId, "bob@example.com", WorkspaceRole.EDITOR));

        assertThat(result.getEmail()).isEqualTo("bob@example.com");
        assertThat(result.getRole()).isEqualTo(WorkspaceRole.EDITOR);
        assertThat(result.getStatus()).isEqualTo(InviteStatus.PENDING);
        assertThat(result.getToken()).isNotBlank();
        assertThat(result.getExpiresAt()).isAfter(Instant.now());
        assertThat(result.getInvitedBy()).isEqualTo("Ana Lima");

        verify(emailPort).sendInvite(any(Invite.class), eq("Acme"), any());
        verify(eventPublisher).publish(InviteAction.INVITED, result, workspaceId, "user-1");
    }

    @Test
    void shouldThrowWhenWorkspaceNotFound() {
        when(workspaceRepository.findById(workspaceId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createInvite(
                new CreateInviteCommand(workspaceId, "bob@example.com", WorkspaceRole.VIEWER)))
                .isInstanceOf(WorkspaceNotFoundException.class);

        verifyNoInteractions(inviteRepository, emailPort, eventPublisher);
    }

    @Test
    void shouldThrowWhenPendingInviteAlreadyExists() {
        when(workspaceRepository.findById(workspaceId)).thenReturn(Optional.of(workspace()));
        when(inviteRepository.findByEmailAndStatus("bob@example.com", InviteStatus.PENDING))
                .thenReturn(Optional.of(invite(InviteStatus.PENDING, Instant.now().plusSeconds(60))));

        assertThatThrownBy(() -> service.createInvite(
                new CreateInviteCommand(workspaceId, "bob@example.com", WorkspaceRole.EDITOR)))
                .isInstanceOf(InviteAlreadyPendingException.class);

        verify(inviteRepository, never()).save(any());
        verifyNoInteractions(emailPort, eventPublisher);
    }

    private Invite invite(InviteStatus status, Instant expiresAt) {
        return Invite.builder()
                .id(UUID.randomUUID()).email("bob@example.com").role(WorkspaceRole.EDITOR)
                .token("token-1").status(status).expiresAt(expiresAt).createdAt(Instant.now())
                .invitedBy("Leo Guedes").build();
    }

    @Test
    void shouldListOnlyPendingInvites() {
        Invite pending = invite(InviteStatus.PENDING, Instant.now().plusSeconds(60));
        when(inviteRepository.findAllByStatus(InviteStatus.PENDING)).thenReturn(List.of(pending));

        assertThat(service.listPendingInvites(workspaceId)).containsExactly(pending);
    }

    @Test
    void shouldRenewExpirationAndSendEmailWhenResendingExpiredInvite() {
        Invite expired = invite(InviteStatus.PENDING, Instant.now().minusSeconds(60));
        when(workspaceRepository.findById(workspaceId)).thenReturn(Optional.of(workspace()));
        when(inviteRepository.findById(expired.getId())).thenReturn(Optional.of(expired));
        when(inviteRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Invite result = service.resendInvite(workspaceId, expired.getId());

        assertThat(result.getId()).isEqualTo(expired.getId());
        assertThat(result.getToken()).isEqualTo("token-1");
        assertThat(result.getInvitedBy()).isEqualTo("Leo Guedes");
        assertThat(result.getStatus()).isEqualTo(InviteStatus.PENDING);
        assertThat(result.getExpiresAt()).isAfter(Instant.now().plusSeconds(71 * 3600));
        verify(emailPort).sendInvite(eq(result), eq("Acme"), any());
        verify(eventPublisher).publish(InviteAction.RESENT, result, workspaceId, "user-1");
    }

    @Test
    void shouldThrowWhenResendingInviteThatIsNotPending() {
        Invite accepted = invite(InviteStatus.ACCEPTED, Instant.now().plusSeconds(60));
        when(workspaceRepository.findById(workspaceId)).thenReturn(Optional.of(workspace()));
        when(inviteRepository.findById(accepted.getId())).thenReturn(Optional.of(accepted));

        assertThatThrownBy(() -> service.resendInvite(workspaceId, accepted.getId()))
                .isInstanceOf(InviteNotPendingException.class);

        verify(inviteRepository, never()).save(any());
        verifyNoInteractions(emailPort);
    }

    @Test
    void shouldRevokeInviteAndInvalidateToken() {
        Invite pending = invite(InviteStatus.PENDING, Instant.now().plusSeconds(60));
        when(inviteRepository.findById(pending.getId())).thenReturn(Optional.of(pending));

        service.revokeInvite(workspaceId, pending.getId());

        ArgumentCaptor<Invite> captor = ArgumentCaptor.forClass(Invite.class);
        verify(inviteRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(InviteStatus.REVOKED);
        verify(inviteTokenRepository).deleteByToken("token-1");
        verify(eventPublisher).publish(InviteAction.REVOKED, captor.getValue(), workspaceId, "user-1");
    }

    @Test
    void shouldThrowWhenRevokingInviteThatDoesNotExist() {
        UUID inviteId = UUID.randomUUID();
        when(inviteRepository.findById(inviteId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.revokeInvite(workspaceId, inviteId))
                .isInstanceOf(InviteNotFoundException.class);

        verifyNoInteractions(inviteTokenRepository, eventPublisher);
    }

    @Test
    void shouldRenewExpiredInviteWithNewRoleWhenInvitingSameEmailAgain() {
        Invite expired = invite(InviteStatus.PENDING, Instant.now().minusSeconds(60));
        when(workspaceRepository.findById(workspaceId)).thenReturn(Optional.of(workspace()));
        when(inviteRepository.findByEmailAndStatus("bob@example.com", InviteStatus.PENDING)).thenReturn(Optional.of(expired));
        lenient().when(inviteRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Invite result = service.createInvite(new CreateInviteCommand(workspaceId, "bob@example.com", WorkspaceRole.VIEWER));

        assertThat(result.getId()).isEqualTo(expired.getId());
        assertThat(result.getRole()).isEqualTo(WorkspaceRole.VIEWER);
        assertThat(result.getInvitedBy()).isEqualTo("Ana Lima");
        assertThat(result.getExpiresAt()).isAfter(Instant.now().plusSeconds(71 * 3600));
        verify(emailPort).sendInvite(eq(result), eq("Acme"), any());
        verify(eventPublisher).publish(InviteAction.INVITED, result, workspaceId, "user-1");
    }

    @Test
    void shouldReportExpiredStatusInInviteInfo() {
        when(inviteTokenRepository.findWorkspaceIdByToken("token-1")).thenReturn(Optional.of(workspaceId));
        when(inviteRepository.findByToken("token-1"))
                .thenReturn(Optional.of(invite(InviteStatus.PENDING, Instant.now().minusSeconds(60))));
        when(workspaceRepository.findById(workspaceId)).thenReturn(Optional.of(workspace()));

        assertThat(service.getInviteInfo("token-1").status()).isEqualTo(InviteStatus.EXPIRED);
    }
}
