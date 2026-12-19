package io.github.cassiocintra.workspace_management.application.service;

import io.github.cassiocintra.workspace_management.domain.workspace.LastAdminPolicy;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceMembership;
import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.application.port.in.WorkspaceUseCase;
import io.github.cassiocintra.workspace_management.application.port.out.WorkspaceMemberRepository;
import io.github.cassiocintra.workspace_management.application.port.out.WorkspaceRepository;
import io.github.cassiocintra.workspace_management.domain.workspace.Workspace;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceMember;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import io.github.cassiocintra.workspace_management.domain.exception.MemberNotFoundException;
import io.github.cassiocintra.workspace_management.domain.exception.WorkspaceNotFoundException;
import io.github.cassiocintra.workspace_management.domain.exception.WorkspaceSlugAlreadyExistsException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@Transactional
public class WorkspaceService implements WorkspaceUseCase {

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;

    public WorkspaceService(WorkspaceRepository workspaceRepository,
                            WorkspaceMemberRepository workspaceMemberRepository) {
        this.workspaceRepository = workspaceRepository;
        this.workspaceMemberRepository = workspaceMemberRepository;
    }

    @Override
    public Workspace createWorkspace(CreateWorkspaceCommand command) {
        if (workspaceRepository.existsBySlug(command.slug())) {
            throw WorkspaceSlugAlreadyExistsException.alreadyExists(command.slug());
        }

        Workspace workspace = Workspace.builder()
                .id(UUID.randomUUID())
                .name(command.name())
                .slug(command.slug())
                .ownerId(command.ownerId())
                .createdAt(Instant.now())
                .build();

        Workspace saved = workspaceRepository.save(workspace);
        log.debug("Workspace persisted [workspaceId={}, slug={}]", saved.getId(), saved.getSlug());

        TenantContext.setWorkspaceId(saved.getId().toString());

        workspaceMemberRepository.save(WorkspaceMember.builder()
                .userId(command.ownerId())
                .email(command.ownerEmail())
                .name(command.ownerName())
                .role(WorkspaceRole.ADMIN)
                .joinedAt(Instant.now())
                .build());
        log.debug("Member persisted [workspaceId={}, userId={}, role={}]", saved.getId(), command.ownerId(), WorkspaceRole.ADMIN);

        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkspaceMember> listMembers(UUID workspaceId) {
        requireWorkspaceExists(workspaceId);
        return workspaceMemberRepository.findAll();
    }

    @Override
    public void changeMemberRole(ChangeMemberRoleCommand command) {
        requireWorkspaceExists(command.workspaceId());
        WorkspaceMember member = workspaceMemberRepository.findByUserId(command.userId())
                .orElseThrow(() -> MemberNotFoundException.notFound(command.userId()));
        if (command.role() != WorkspaceRole.ADMIN) {
            LastAdminPolicy.requireAnotherAdmin(workspaceMemberRepository.findAdminsForUpdate(), command.userId());
        }
        workspaceMemberRepository.save(member.withRole(command.role()));
        log.debug("Member persisted [workspaceId={}, userId={}, role={}]", command.workspaceId(), command.userId(), command.role());
    }

    @Override
    public void removeMember(RemoveMemberCommand command) {
        requireWorkspaceExists(command.workspaceId());
        LastAdminPolicy.requireAnotherAdmin(workspaceMemberRepository.findAdminsForUpdate(), command.userId());
        workspaceMemberRepository.deleteByUserId(command.userId());
        log.debug("Member deleted [workspaceId={}, userId={}]", command.workspaceId(), command.userId());
    }

    private void requireWorkspaceExists(UUID workspaceId) {
        workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> WorkspaceNotFoundException.notFound(workspaceId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkspaceMembership> listUserWorkspaces(String userId) {
        return workspaceMemberRepository.findMembershipsByUserId(userId);
    }

    @Override
    public void registerAccess(UUID workspaceId, String userId) {
        workspaceMemberRepository.updateLastAccessedAt(workspaceId, userId, Instant.now());
    }
}
