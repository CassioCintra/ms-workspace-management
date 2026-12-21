package io.github.cassiocintra.workspace_management.application.service;

import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.application.port.in.InviteUseCase;
import io.github.cassiocintra.workspace_management.application.port.out.EventPublisher;
import io.github.cassiocintra.workspace_management.application.port.out.InviteEmailQueue;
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
import io.github.cassiocintra.workspace_management.domain.invite.InviteEmail;
import io.github.cassiocintra.workspace_management.domain.invite.InviteStatus;
import io.github.cassiocintra.workspace_management.domain.workspace.Workspace;
import java.util.HashMap;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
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
    private final InviteEmailQueue emailQueue;

    public InviteService(InviteRepository inviteRepository,
                         InviteTokenRepository inviteTokenRepository,
                         WorkspaceRepository workspaceRepository,
                         EventPublisher eventPublisher,
                         InviteEmailQueue emailQueue) {
        this.inviteRepository = inviteRepository;
        this.inviteTokenRepository = inviteTokenRepository;
        this.workspaceRepository = workspaceRepository;
        this.eventPublisher = eventPublisher;
        this.emailQueue = emailQueue;
    }

    @Override
    public PendingInvite createInvite(CreateInviteCommand command) {
        log.debug("Creating invite [workspaceId={}, role={}, invitedBy={}]",
                command.workspaceId(), command.role(), TenantContext.getUserId());

        workspaceRepository.findById(command.workspaceId())
                .orElseThrow(() -> WorkspaceNotFoundException.notFound(command.workspaceId()));

        Invite saved = inviteRepository.findByEmailAndStatus(command.email(), InviteStatus.PENDING)
                .map(pending -> renewExpiredInvite(pending, command))
                .orElseGet(() -> saveNewInvite(command));
        log.debug("Invite persisted [inviteId={}]", saved.getId());

        var email = queueEmail(saved, command.workspaceId());
        eventPublisher.publish(InviteAction.INVITED, saved, command.workspaceId(), TenantContext.getUserId());

        return new PendingInvite(saved, email);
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

        log.debug("Invite info retrieved [inviteId={}, workspaceId={}, role={}, status={}]",
                invite.getId(), workspaceId, invite.getRole(), invite.getStatus());

        return new InviteInfo(invite.getEmail(), workspace.getName(), invite.getRole(),
                invite.getExpiresAt(), invite.statusAt(Instant.now()), invite.getInvitedBy());
    }

    @Override
    @Transactional(readOnly = true)
    public List<PendingInvite> listPendingInvites(UUID workspaceId) {
        var invites = inviteRepository.findAllByStatus(InviteStatus.PENDING);
        var emails = new HashMap<UUID, InviteEmail>();
        emailQueue.findByInviteIds(invites.stream().map(Invite::getId).toList())
                .forEach(email -> emails.put(email.getInviteId(), email));
        return invites.stream()
                .map(invite -> new PendingInvite(invite,
                        emails.getOrDefault(invite.getId(), InviteEmail.alreadySent(invite.getId()))))
                .toList();
    }

    @Override
    public PendingInvite resendInvite(UUID workspaceId, UUID inviteId) {
        workspaceRepository.findById(workspaceId)
                .orElseThrow(() -> WorkspaceNotFoundException.notFound(workspaceId));
        Invite renewed = inviteRepository.save(requirePendingInvite(inviteId).renewUntil(newExpiration()));

        var email = queueEmail(renewed, workspaceId);
        log.debug("Invite resent [inviteId={}, workspaceId={}, resentBy={}]",
                inviteId, workspaceId, TenantContext.getUserId());
        eventPublisher.publish(InviteAction.RESENT, renewed, workspaceId, TenantContext.getUserId());
        return new PendingInvite(renewed, email);
    }

    @Override
    public void revokeInvite(UUID workspaceId, UUID inviteId) {
        Invite invite = requirePendingInvite(inviteId);

        Invite revoked = invite.revoke();
        inviteRepository.save(revoked);
        inviteTokenRepository.deleteByToken(invite.getToken());
        emailQueue.delete(inviteId);
        log.debug("Invite revoked [inviteId={}, workspaceId={}, revokedBy={}]",
                inviteId, workspaceId, TenantContext.getUserId());

        eventPublisher.publish(InviteAction.REVOKED, revoked, workspaceId, TenantContext.getUserId());
    }

    private Invite renewExpiredInvite(Invite pending, CreateInviteCommand command) {
        if (pending.statusAt(Instant.now()) != InviteStatus.EXPIRED) {
            log.warn("Duplicate invite attempt [workspaceId={}, inviteId={}]", command.workspaceId(), pending.getId());
            throw InviteAlreadyPendingException.alreadyPending();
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

    private InviteEmail queueEmail(Invite invite, UUID workspaceId) {
        var email = InviteEmail.queued(invite.getId(), workspaceId, TenantContext.getUserName(), Instant.now(),
                MDC.get("correlator"));
        emailQueue.save(email);
        log.info("Invite email queued [inviteId={}]", invite.getId());
        return email;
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
