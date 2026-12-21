package io.github.cassiocintra.workspace_management.application.service;

import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.application.port.in.AcceptInviteUseCase.AcceptInviteCommand;
import io.github.cassiocintra.workspace_management.application.port.out.EventPublisher;
import io.github.cassiocintra.workspace_management.application.port.out.InviteRepository;
import io.github.cassiocintra.workspace_management.application.port.out.InviteTokenRepository;
import io.github.cassiocintra.workspace_management.application.port.out.WorkspaceMemberRepository;
import io.github.cassiocintra.workspace_management.domain.event.InviteAction;
import io.github.cassiocintra.workspace_management.domain.exception.LastAdminException;
import io.github.cassiocintra.workspace_management.domain.invite.Invite;
import io.github.cassiocintra.workspace_management.domain.invite.InviteStatus;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceMember;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AcceptInviteServiceTest {

    @Mock private InviteTokenRepository inviteTokenRepository;
    @Mock private InviteRepository inviteRepository;
    @Mock private WorkspaceMemberRepository workspaceMemberRepository;
    @Mock private EventPublisher eventPublisher;

    @InjectMocks
    private AcceptInviteService service;

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void shouldThrowWhenLastAdminAcceptsInviteWithLowerRole() {
        TenantContext.setUserId("u1");
        when(inviteTokenRepository.findWorkspaceIdByToken("t")).thenReturn(Optional.of(UUID.randomUUID()));
        when(inviteRepository.findByToken("t")).thenReturn(Optional.of(Invite.builder()
                .token("t").role(WorkspaceRole.VIEWER).status(InviteStatus.PENDING)
                .expiresAt(Instant.now().plusSeconds(60)).build()));
        lenient().when(workspaceMemberRepository.findAdminsForUpdate())
                .thenReturn(List.of(WorkspaceMember.builder().userId("u1").role(WorkspaceRole.ADMIN).build()));

        assertThatThrownBy(() -> service.acceptInvite(new AcceptInviteCommand("t")))
                .isInstanceOf(LastAdminException.class);

        verify(workspaceMemberRepository, never()).save(any());
    }

    @Test
    void shouldPublishWhoAcceptedTheInvite() {
        var workspaceId = UUID.randomUUID();
        var invite = Invite.builder().token("t").email("bob@example.com").role(WorkspaceRole.EDITOR)
                .status(InviteStatus.PENDING).expiresAt(Instant.now().plusSeconds(60)).build();
        TenantContext.setUserId("bob");
        when(inviteTokenRepository.findWorkspaceIdByToken("t")).thenReturn(Optional.of(workspaceId));
        when(inviteRepository.findByToken("t")).thenReturn(Optional.of(invite));

        assertThat(service.acceptInvite(new AcceptInviteCommand("t"))).isEqualTo(workspaceId);

        verify(eventPublisher).publish(InviteAction.ACCEPTED, invite, workspaceId, "bob");
    }
}
