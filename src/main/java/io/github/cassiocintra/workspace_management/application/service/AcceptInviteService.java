package io.github.cassiocintra.workspace_management.application.service;

import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.application.port.in.AcceptInviteUseCase;
import io.github.cassiocintra.workspace_management.application.port.out.EventPublisher;
import io.github.cassiocintra.workspace_management.application.port.out.InviteRepository;
import io.github.cassiocintra.workspace_management.application.port.out.InviteTokenRepository;
import io.github.cassiocintra.workspace_management.application.port.out.WorkspaceMemberRepository;
import io.github.cassiocintra.workspace_management.domain.event.InviteAction;
import io.github.cassiocintra.workspace_management.domain.exception.InviteEmailMismatchException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteExpiredException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteTokenNotFoundException;
import io.github.cassiocintra.workspace_management.domain.invite.Invite;
import io.github.cassiocintra.workspace_management.domain.invite.InviteStatus;
import io.github.cassiocintra.workspace_management.domain.workspace.LastAdminPolicy;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceMember;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
public class AcceptInviteService implements AcceptInviteUseCase {

    private final InviteTokenRepository inviteTokenRepository;
    private final InviteRepository inviteRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final EventPublisher eventPublisher;

    public AcceptInviteService(InviteTokenRepository inviteTokenRepository,
                               InviteRepository inviteRepository,
                               WorkspaceMemberRepository workspaceMemberRepository,
                               EventPublisher eventPublisher) {
        this.inviteTokenRepository = inviteTokenRepository;
        this.inviteRepository = inviteRepository;
        this.workspaceMemberRepository = workspaceMemberRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public UUID acceptInvite(AcceptInviteCommand command) {
        log.debug("Accepting invite [userId={}]", TenantContext.getUserId());

        UUID workspaceId = getWorkspaceId(command);

        Invite invite = getInvite(command);

        String jwtEmail = getJwtEmail(invite);

        if (invite.getRole() != WorkspaceRole.ADMIN) {
            LastAdminPolicy.requireAnotherAdmin(
                    workspaceMemberRepository.findAdminsForUpdate(),
                    TenantContext.getUserId()
            );
        }
        workspaceMemberRepository.save(WorkspaceMember.builder()
                .userId(TenantContext.getUserId())
                .email(jwtEmail)
                .name(TenantContext.getUserName())
                .role(invite.getRole())
                .joinedAt(Instant.now())
                .build());

        inviteRepository.save(invite.accept());
        inviteTokenRepository.deleteByToken(command.token());
        eventPublisher.publish(InviteAction.ACCEPTED, invite, workspaceId, TenantContext.getUserId());

        log.debug("Member added from the invite [userId={}, workspaceId={}, role={}]",
                TenantContext.getUserId(), workspaceId, invite.getRole());
        return workspaceId;
    }

    private static @Nullable String getJwtEmail(Invite invite) {
        String jwtEmail = TenantContext.getUserEmail();
        if (jwtEmail != null && !jwtEmail.equalsIgnoreCase(invite.getEmail())) {
            log.warn("Email mismatch on invite accept [inviteId={}, userId={}]", invite.getId(), TenantContext.getUserId());
            throw InviteEmailMismatchException.mismatch();
        }
        return jwtEmail;
    }

    private @NonNull Invite getInvite(AcceptInviteCommand command) {
        Invite invite = inviteRepository.findByToken(command.token())
                .orElseThrow(InviteTokenNotFoundException::notFound);

        if (invite.getStatus() != InviteStatus.PENDING) {
            log.warn("Invite already used or expired [inviteId={}, status={}]", invite.getId(), invite.getStatus());
            throw InviteTokenNotFoundException.notFound();
        }

        if (invite.statusAt(Instant.now()) == InviteStatus.EXPIRED) {
            log.warn("Invite expired [inviteId={}, expiredAt={}]", invite.getId(), invite.getExpiresAt());
            throw InviteExpiredException.expired();
        }
        return invite;
    }

    private @NonNull UUID getWorkspaceId(AcceptInviteCommand command) {
        UUID workspaceId = inviteTokenRepository.findWorkspaceIdByToken(command.token())
                .orElseThrow(() -> {
                    log.warn("Invite token not found or already used");
                    return InviteTokenNotFoundException.notFound();
                });

        TenantContext.setWorkspaceId(workspaceId.toString());
        log.debug("Workspace resolved from token [workspaceId={}]", workspaceId);
        return workspaceId;
    }
}
