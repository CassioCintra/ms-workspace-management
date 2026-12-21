package io.github.cassiocintra.workspace_management.application.service;

import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.application.port.in.WorkspaceUseCase;
import io.github.cassiocintra.workspace_management.application.port.out.EventPublisher;
import io.github.cassiocintra.workspace_management.application.port.out.WorkspaceMemberRepository;
import io.github.cassiocintra.workspace_management.application.port.out.WorkspaceRepository;
import io.github.cassiocintra.workspace_management.domain.event.WorkspaceAction;
import io.github.cassiocintra.workspace_management.domain.exception.MemberNotFoundException;
import io.github.cassiocintra.workspace_management.domain.exception.WorkspaceNotFoundException;
import io.github.cassiocintra.workspace_management.domain.exception.WorkspaceSlugAlreadyExistsException;
import io.github.cassiocintra.workspace_management.domain.workspace.LastAdminPolicy;
import io.github.cassiocintra.workspace_management.domain.workspace.Workspace;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceMember;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceMembership;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@Transactional
public class WorkspaceService implements WorkspaceUseCase {

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final EventPublisher eventPublisher;

    public WorkspaceService(WorkspaceRepository workspaceRepository,
                            WorkspaceMemberRepository workspaceMemberRepository,
                            EventPublisher eventPublisher) {
        this.workspaceRepository = workspaceRepository;
        this.workspaceMemberRepository = workspaceMemberRepository;
        this.eventPublisher = eventPublisher;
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

        eventPublisher.publish(WorkspaceAction.WORKSPACE_CREATED, saved.getId(), command.ownerId(),
                saved.getId().toString(), Map.of("name", saved.getName(), "slug", saved.getSlug()));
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
        if (member.getRole() != command.role()) {
            eventPublisher.publish(WorkspaceAction.MEMBER_ROLE_CHANGED, command.workspaceId(), TenantContext.getUserId(),
                    command.userId(), withMemberName(member, Map.of("previousRole", member.getRole(), "role", command.role())));
        }
    }

    @Override
    public void removeMember(RemoveMemberCommand command) {
        requireWorkspaceExists(command.workspaceId());
        LastAdminPolicy.requireAnotherAdmin(workspaceMemberRepository.findAdminsForUpdate(), command.userId());
        var removed = workspaceMemberRepository.findByUserId(command.userId());
        workspaceMemberRepository.deleteByUserId(command.userId());
        log.debug("Member deleted [workspaceId={}, userId={}]", command.workspaceId(), command.userId());
        removed.ifPresent(member -> eventPublisher.publish(WorkspaceAction.MEMBER_REMOVED, command.workspaceId(),
                TenantContext.getUserId(), command.userId(), withMemberName(member, Map.of("role", member.getRole()))));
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

    private static Map<String, Object> withMemberName(WorkspaceMember member, Map<String, Object> details) {
        if (member.getName() == null) return details;
        var named = new HashMap<String, Object>(details);
        named.put("memberName", member.getName());
        return named;
    }
}
