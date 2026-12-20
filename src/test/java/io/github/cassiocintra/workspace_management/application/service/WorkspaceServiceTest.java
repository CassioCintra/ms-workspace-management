package io.github.cassiocintra.workspace_management.application.service;

import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.application.port.in.WorkspaceUseCase.ChangeMemberRoleCommand;
import io.github.cassiocintra.workspace_management.application.port.in.WorkspaceUseCase.CreateWorkspaceCommand;
import io.github.cassiocintra.workspace_management.application.port.in.WorkspaceUseCase.RemoveMemberCommand;
import io.github.cassiocintra.workspace_management.application.port.out.EventPublisher;
import io.github.cassiocintra.workspace_management.application.port.out.WorkspaceMemberRepository;
import io.github.cassiocintra.workspace_management.application.port.out.WorkspaceRepository;
import io.github.cassiocintra.workspace_management.domain.event.WorkspaceAction;
import io.github.cassiocintra.workspace_management.domain.exception.LastAdminException;
import io.github.cassiocintra.workspace_management.domain.exception.MemberNotFoundException;
import io.github.cassiocintra.workspace_management.domain.exception.WorkspaceNotFoundException;
import io.github.cassiocintra.workspace_management.domain.exception.WorkspaceSlugAlreadyExistsException;
import io.github.cassiocintra.workspace_management.domain.workspace.Workspace;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceMember;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceMembership;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import static org.mockito.ArgumentMatchers.eq;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkspaceServiceTest {

    @Mock
    private WorkspaceRepository workspaceRepository;

    @Mock
    private WorkspaceMemberRepository workspaceMemberRepository;

    @Mock
    private EventPublisher eventPublisher;

    @InjectMocks
    private WorkspaceService service;

    @BeforeEach
    void setUp() {
        TenantContext.setUserId("ana");
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private Workspace workspace(UUID id) {
        return Workspace.builder()
                .id(id).name("Acme").slug("acme")
                .ownerId("user-1").createdAt(Instant.now()).build();
    }

    private WorkspaceMember member(String userId, WorkspaceRole role) {
        return WorkspaceMember.builder()
                .userId(userId).role(role).joinedAt(Instant.now()).build();
    }

    // ── CREATE ────────────────────────────────────────────────────────────────

    @Test
    void shouldCreateWorkspaceAndProvisionTenantSchema() {
        UUID id = UUID.randomUUID();
        when(workspaceRepository.save(any())).thenReturn(workspace(id));

        Workspace result = service.createWorkspace(new CreateWorkspaceCommand("Acme", "acme", "user-1", "user1@acme.com", "User One"));

        assertThat(result.getName()).isEqualTo("Acme");
    }

    @Test
    void shouldAddOwnerAsAdminWhenCreatingWorkspace() {
        UUID id = UUID.randomUUID();
        when(workspaceRepository.save(any())).thenReturn(workspace(id));

        service.createWorkspace(new CreateWorkspaceCommand("Acme", "acme", "user-1", "user1@acme.com", "User One"));

        ArgumentCaptor<WorkspaceMember> captor = ArgumentCaptor.forClass(WorkspaceMember.class);
        verify(workspaceMemberRepository).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo("user-1");
        assertThat(captor.getValue().getRole()).isEqualTo(WorkspaceRole.ADMIN);
    }

    @Test
    void shouldRejectWorkspaceWhenSlugAlreadyExists() {
        when(workspaceRepository.existsBySlug("acme")).thenReturn(true);

        assertThatThrownBy(() -> service.createWorkspace(new CreateWorkspaceCommand("Acme", "acme", "user-1", "user1@acme.com", "User One")))
                .isInstanceOf(WorkspaceSlugAlreadyExistsException.class);

        verify(workspaceRepository, never()).save(any());
        verifyNoInteractions(workspaceMemberRepository);
    }

    // ── LIST MEMBERS ──────────────────────────────────────────────────────────

    @Test
    void shouldListMembersWhenWorkspaceExists() {
        UUID id = UUID.randomUUID();
        when(workspaceRepository.findById(id)).thenReturn(Optional.of(workspace(id)));
        when(workspaceMemberRepository.findAll()).thenReturn(List.of(member("u1", WorkspaceRole.ADMIN)));

        List<WorkspaceMember> result = service.listMembers(id);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getUserId()).isEqualTo("u1");
    }

    @Test
    void shouldThrowWhenListingMembersOfNonExistentWorkspace() {
        UUID id = UUID.randomUUID();
        when(workspaceRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.listMembers(id))
                .isInstanceOf(WorkspaceNotFoundException.class);

        verify(workspaceMemberRepository, never()).findAll();
    }

    // ── CHANGE ROLE ───────────────────────────────────────────────────────────

    @Test
    void shouldChangeMemberRoleWhenMemberExists() {
        UUID workspaceId = UUID.randomUUID();
        when(workspaceRepository.findById(workspaceId)).thenReturn(Optional.of(workspace(workspaceId)));
        when(workspaceMemberRepository.findByUserId("u1")).thenReturn(Optional.of(member("u1", WorkspaceRole.EDITOR)));

        service.changeMemberRole(new ChangeMemberRoleCommand(workspaceId, "u1", WorkspaceRole.ADMIN));

        ArgumentCaptor<WorkspaceMember> captor = ArgumentCaptor.forClass(WorkspaceMember.class);
        verify(workspaceMemberRepository).save(captor.capture());
        assertThat(captor.getValue().getRole()).isEqualTo(WorkspaceRole.ADMIN);
    }

    @Test
    void shouldThrowWhenChangingRoleOfNonExistentMember() {
        UUID workspaceId = UUID.randomUUID();
        when(workspaceRepository.findById(workspaceId)).thenReturn(Optional.of(workspace(workspaceId)));
        when(workspaceMemberRepository.findByUserId("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.changeMemberRole(
                new ChangeMemberRoleCommand(workspaceId, "ghost", WorkspaceRole.ADMIN)))
                .isInstanceOf(MemberNotFoundException.class);

        verify(workspaceMemberRepository, never()).save(any());
    }

    @Test
    void shouldThrowWhenChangingRoleInNonExistentWorkspace() {
        UUID id = UUID.randomUUID();
        when(workspaceRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.changeMemberRole(
                new ChangeMemberRoleCommand(id, "u1", WorkspaceRole.VIEWER)))
                .isInstanceOf(WorkspaceNotFoundException.class);
    }

    // ── REMOVE MEMBER ─────────────────────────────────────────────────────────

    @Test
    void shouldRemoveMemberWhenWorkspaceExists() {
        UUID workspaceId = UUID.randomUUID();
        when(workspaceRepository.findById(workspaceId)).thenReturn(Optional.of(workspace(workspaceId)));

        service.removeMember(new RemoveMemberCommand(workspaceId, "u1"));

        verify(workspaceMemberRepository).deleteByUserId("u1");
    }

    @Test
    void shouldThrowWhenRemovingMemberFromNonExistentWorkspace() {
        UUID id = UUID.randomUUID();
        when(workspaceRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.removeMember(new RemoveMemberCommand(id, "u1")))
                .isInstanceOf(WorkspaceNotFoundException.class);

        verify(workspaceMemberRepository, never()).deleteByUserId(any());
    }

    // ── USER WORKSPACES ───────────────────────────────────────────────────────

    @Test
    void shouldListWorkspacesOfUserInRepositoryOrder() {
        WorkspaceMembership recent = WorkspaceMembership.builder().workspace(workspace(UUID.randomUUID())).build();
        WorkspaceMembership older = WorkspaceMembership.builder().workspace(workspace(UUID.randomUUID())).build();
        when(workspaceMemberRepository.findMembershipsByUserId("user-1")).thenReturn(List.of(recent, older));

        assertThat(service.listUserWorkspaces("user-1")).containsExactly(recent, older);
    }

    @Test
    void shouldRegisterAccessWithCurrentTime() {
        UUID id = UUID.randomUUID();
        Instant before = Instant.now();

        service.registerAccess(id, "user-1");

        ArgumentCaptor<Instant> captor = ArgumentCaptor.forClass(Instant.class);
        verify(workspaceMemberRepository).updateLastAccessedAt(eq(id), eq("user-1"), captor.capture());
        assertThat(captor.getValue()).isBetween(before, Instant.now());
    }

    // ── LAST ADMIN ────────────────────────────────────────────────────────────

    @Test
    void shouldThrowWhenDemotingTheLastAdmin() {
        UUID id = UUID.randomUUID();
        WorkspaceMember admin = member("u1", WorkspaceRole.ADMIN);
        when(workspaceRepository.findById(id)).thenReturn(Optional.of(workspace(id)));
        lenient().when(workspaceMemberRepository.findByUserId("u1")).thenReturn(Optional.of(admin));
        lenient().when(workspaceMemberRepository.findAdminsForUpdate()).thenReturn(List.of(admin));

        assertThatThrownBy(() -> service.changeMemberRole(new ChangeMemberRoleCommand(id, "u1", WorkspaceRole.VIEWER)))
                .isInstanceOf(LastAdminException.class);

        verify(workspaceMemberRepository, never()).save(any());
    }

    @Test
    void shouldThrowWhenRemovingTheLastAdmin() {
        UUID id = UUID.randomUUID();
        when(workspaceRepository.findById(id)).thenReturn(Optional.of(workspace(id)));
        lenient().when(workspaceMemberRepository.findAdminsForUpdate())
                .thenReturn(List.of(member("u1", WorkspaceRole.ADMIN)));

        assertThatThrownBy(() -> service.removeMember(new RemoveMemberCommand(id, "u1")))
                .isInstanceOf(LastAdminException.class);

        verify(workspaceMemberRepository, never()).deleteByUserId(any());
    }

    @Test
    void shouldRemoveAdminWhenAnotherAdminRemains() {
        UUID id = UUID.randomUUID();
        when(workspaceRepository.findById(id)).thenReturn(Optional.of(workspace(id)));
        lenient().when(workspaceMemberRepository.findAdminsForUpdate())
                .thenReturn(List.of(member("u1", WorkspaceRole.ADMIN), member("u2", WorkspaceRole.ADMIN)));

        service.removeMember(new RemoveMemberCommand(id, "u1"));

        verify(workspaceMemberRepository).deleteByUserId("u1");
    }

    // ── EVENTS ────────────────────────────────────────────────────────────────

    @Test
    void shouldPublishTheCreationOfTheWorkspace() {
        UUID id = UUID.randomUUID();
        when(workspaceRepository.save(any())).thenReturn(workspace(id));

        service.createWorkspace(new CreateWorkspaceCommand("Acme", "acme", "user-1", "user1@acme.com", "User One"));

        verify(eventPublisher).publish(WorkspaceAction.WORKSPACE_CREATED, id, "user-1", id.toString(),
                Map.of("name", "Acme", "slug", "acme"));
    }

    @Test
    void shouldPublishThePreviousAndTheNewRole() {
        UUID id = UUID.randomUUID();
        when(workspaceRepository.findById(id)).thenReturn(Optional.of(workspace(id)));
        when(workspaceMemberRepository.findByUserId("bob")).thenReturn(Optional.of(member("bob", WorkspaceRole.VIEWER)));

        service.changeMemberRole(new ChangeMemberRoleCommand(id, "bob", WorkspaceRole.EDITOR));

        verify(eventPublisher).publish(WorkspaceAction.MEMBER_ROLE_CHANGED, id, "ana", "bob",
                Map.of("previousRole", WorkspaceRole.VIEWER, "role", WorkspaceRole.EDITOR));
    }

    @Test
    void shouldPublishNothingWhenTheRoleIsTheSame() {
        UUID id = UUID.randomUUID();
        when(workspaceRepository.findById(id)).thenReturn(Optional.of(workspace(id)));
        when(workspaceMemberRepository.findByUserId("bob")).thenReturn(Optional.of(member("bob", WorkspaceRole.EDITOR)));

        service.changeMemberRole(new ChangeMemberRoleCommand(id, "bob", WorkspaceRole.EDITOR));

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void shouldPublishTheRemovalOfAMember() {
        UUID id = UUID.randomUUID();
        when(workspaceRepository.findById(id)).thenReturn(Optional.of(workspace(id)));
        when(workspaceMemberRepository.findByUserId("bob")).thenReturn(Optional.of(member("bob", WorkspaceRole.EDITOR)));

        service.removeMember(new RemoveMemberCommand(id, "bob"));

        verify(eventPublisher).publish(WorkspaceAction.MEMBER_REMOVED, id, "ana", "bob", Map.of("role", WorkspaceRole.EDITOR));
    }

    @Test
    void shouldPublishNothingWhenWhoIsRemovedWasNotAMember() {
        UUID id = UUID.randomUUID();
        when(workspaceRepository.findById(id)).thenReturn(Optional.of(workspace(id)));
        when(workspaceMemberRepository.findByUserId("ghost")).thenReturn(Optional.empty());

        service.removeMember(new RemoveMemberCommand(id, "ghost"));

        verifyNoInteractions(eventPublisher);
    }
}
