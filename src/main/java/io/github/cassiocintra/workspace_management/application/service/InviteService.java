package io.github.cassiocintra.workspace_management.application.service;

import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.application.port.in.InviteUseCase;
import io.github.cassiocintra.workspace_management.application.port.out.EmailPort;
import io.github.cassiocintra.workspace_management.application.port.out.EventPublisher;
import io.github.cassiocintra.workspace_management.application.port.out.InviteRepository;
import io.github.cassiocintra.workspace_management.application.port.out.InviteTokenRepository;
import io.github.cassiocintra.workspace_management.application.port.out.WorkspaceRepository;
import io.github.cassiocintra.workspace_management.domain.event.InviteAction;
import io.github.cassiocintra.workspace_management.domain.exception.InviteAlreadyPendingException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteNotFoundException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteNotPendingException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteTokenNotFoundException;
import io.github.cassiocintra.workspace_management.domain.exception.WorkspaceNotFoundException;
import io.github.cassiocintra.workspace_management.domain.invite.Invite;
import io.github.cassiocintra.workspace_management.domain.invite.InviteStatus;
import io.github.cassiocintra.workspace_management.domain.workspace.Workspace;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Slf4j
@Service
@Transactional
public class InviteService implements InviteUseCase {

    private final InviteRepository inviteRepository;
    private final InviteTokenRepository inviteTokenRepository;
    private final WorkspaceRepository workspaceRepository;
    private final EventPublisher eventPublisher;
    private final EmailPort emailPort;

    public InviteService(InviteRepository inviteRepository,
                         InviteTokenRepository inviteTokenRepository,
                         WorkspaceRepository workspaceRepository,
                         EventPublisher eventPublisher,
                         EmailPort emailPort) {
        this.inviteRepository = inviteRepository;
        this.inviteTokenRepository = inviteTokenRepository;
        this.workspaceRepository = workspaceRepository;
        this.eventPublisher = eventPublisher;
        this.emailPort = emailPort;
    }

    @Override
    public Invite createInvite(CreateInviteCommand command) {
        log.debug("Creating invite [workspaceId={}, email={}, role={}, invitedBy={}]",
                command.workspaceId(), command.email(), command.role(), TenantContext.getUserId());

        Workspace workspace = workspaceRepository.findById(command.workspaceId())
                .orElseThrow(() -> WorkspaceNotFoundException.notFound(command.workspaceId()));

        Invite saved = inviteRepository.findByEmailAndStatus(command.email(), InviteStatus.PENDING)
                .map(pending -> renewExpiredInvite(pending, command))
                .orElseGet(() -> saveNewInvite(command));
        log.debug("Invite persisted [inviteId={}]", saved.getId());

        emailPort.sendInvite(saved, workspace.getName(), TenantContext.getUserName());
        log.info("Invite email sent [inviteId={}, to={}, workspace={}]",
                saved.getId(), saved.getEmail(), workspace.getName());

        eventPublisher.publish(InviteAction.INVITED, saved, command.workspaceId(), TenantContext.getUserId());

        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public InviteInfo getInviteInfo(String token) {
        UUID workspaceId = inviteTokenRepository.findWorkspaceIdByToken(token)
                .orElseThrow(InviteTokenNotFoundException::notFound);

        TenantContext.setWorkspaceId(workspaceId.toString());

        Invite invite = inviteRepository.findByToken(token)
                .orElseThrow(InviteTokenNotFoundException::notFound);

        Workspace workspace = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> WorkspaceNotFoundException.notFound(workspaceId));

        log.debug("Invite info retrieved [email={}, workspace={}, role={}, status={}]",
                invite.getEmail(), workspace.getName(), invite.getRole(), invite.getStatus());

        return new InviteInfo(invite.getEmail(), workspace.getName(), invite.getRole(),
                invite.getExpiresAt(), invite.statusAt(Instant.now()), invite.getInvitedBy());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Invite> listPendingInvites(UUID workspaceId) {
        return inviteRepository.findAllByStatus(InviteStatus.PENDING);
    }

    @Override
    public Invite resendInvite(UUID workspaceId, UUID inviteId) {
        Workspace workspace = workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> WorkspaceNotFoundException.notFound(workspaceId));
        Invite renewed = inviteRepository.save(requirePendingInvite(inviteId).renewUntil(newExpiration()));

        emailPort.sendInvite(renewed, workspace.getName(), TenantContext.getUserName());
        log.debug("Invite resent [inviteId={}, workspaceId={}, resentBy={}]",
                inviteId, workspaceId, TenantContext.getUserId());
        eventPublisher.publish(InviteAction.RESENT, renewed, workspaceId, TenantContext.getUserId());
        return renewed;
    }

    @Override
    public void revokeInvite(UUID workspaceId, UUID inviteId) {
        Invite invite = requirePendingInvite(inviteId);

        Invite revoked = invite.revoke();
        inviteRepository.save(revoked);
        inviteTokenRepository.deleteByToken(invite.getToken());
        log.debug("Invite revoked [inviteId={}, workspaceId={}, revokedBy={}]",
                inviteId, workspaceId, TenantContext.getUserId());

        eventPublisher.publish(InviteAction.REVOKED, revoked, workspaceId, TenantContext.getUserId());
    }

    private Invite renewExpiredInvite(Invite pending, CreateInviteCommand command) {
        if (pending.statusAt(Instant.now()) != InviteStatus.EXPIRED) {
            log.warn("Duplicate invite attempt [workspaceId={}, email={}]", command.workspaceId(), command.email());
            throw InviteAlreadyPendingException.alreadyPending(command.email());
        }
        return inviteRepository.save(pending.invitedAgain(command.role(), TenantContext.getUserName()).renewUntil(newExpiration()));
    }

    private Invite saveNewInvite(CreateInviteCommand command) {
        Invite saved = inviteRepository.save(Invite.builder()
                .id(UUID.randomUUID())
                .email(command.email())
                .role(command.role())
                .token(UUID.randomUUID().toString())
                .expiresAt(newExpiration())
                .status(InviteStatus.PENDING)
                .createdAt(Instant.now())
                .invitedBy(TenantContext.getUserName())
                .build());
        inviteTokenRepository.save(command.workspaceId(), saved.getToken());
        return saved;
    }

    private Invite requirePendingInvite(UUID inviteId) {
        Invite invite = inviteRepository.findById(inviteId)
                .orElseThrow(() -> InviteNotFoundException.notFound(inviteId));
        if (invite.getStatus() != InviteStatus.PENDING) {
            throw InviteNotPendingException.notPending(inviteId);
        }
        return invite;
    }

    private static Instant newExpiration() {
        return Instant.now().plus(72, ChronoUnit.HOURS);
    }
}
