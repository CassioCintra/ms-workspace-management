package io.github.cassiocintra.workspace_management.application.service;

import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.application.port.in.SendInviteEmailsUseCase;
import io.github.cassiocintra.workspace_management.application.port.out.EmailPort;
import io.github.cassiocintra.workspace_management.application.port.out.InviteEmailQueue;
import io.github.cassiocintra.workspace_management.application.port.out.InviteRepository;
import io.github.cassiocintra.workspace_management.application.port.out.WorkspaceRepository;
import io.github.cassiocintra.workspace_management.domain.exception.InviteEmailRejectedException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteEmailUnavailableException;
import io.github.cassiocintra.workspace_management.domain.invite.InviteEmail;
import io.github.cassiocintra.workspace_management.domain.invite.InviteStatus;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Service
public class InviteEmailService implements SendInviteEmailsUseCase {

    private static final int BATCH = 5;

    private final InviteEmailQueue queue;
    private final InviteRepository inviteRepository;
    private final WorkspaceRepository workspaceRepository;
    private final EmailPort emailPort;

    public InviteEmailService(InviteEmailQueue queue,
                              InviteRepository inviteRepository,
                              WorkspaceRepository workspaceRepository,
                              EmailPort emailPort) {
        this.queue = queue;
        this.inviteRepository = inviteRepository;
        this.workspaceRepository = workspaceRepository;
        this.emailPort = emailPort;
    }

    @Override
    @Transactional
    public int sendDue() {
        var due = queue.lockDue(Instant.now(), BATCH);
        due.forEach(this::send);
        return due.size();
    }

    private void send(InviteEmail email) {
        TenantContext.setWorkspaceId(email.getWorkspaceId().toString());
        try (var ignored = MDC.putCloseable("correlator", email.getCorrelator())) {
            log.info("Sending invite email [inviteId={}, attempt={}]", email.getInviteId(), email.getAttempts() + 1);
            var invite = inviteRepository.findById(email.getInviteId())
                    .filter(found -> found.statusAt(Instant.now()) == InviteStatus.PENDING);
            var workspace = workspaceRepository.findById(email.getWorkspaceId());
            if (invite.isEmpty() || workspace.isEmpty()) {
                queue.delete(email.getInviteId());
                log.info("Invite email dropped, the invite is no longer pending [inviteId={}]", email.getInviteId());
                return;
            }
            emailPort.sendInvite(invite.get(), workspace.get().getName(), email.getInviterName());
            queue.save(email.sent());
            log.info("Invite email sent [inviteId={}, attempt={}]", email.getInviteId(), email.getAttempts() + 1);
        } catch (InviteEmailRejectedException ex) {
            queue.save(email.rejected());
            log.warn("Invite email rejected by the provider [inviteId={}, reason={}]",
                    email.getInviteId(), ex.getMessage());
        } catch (InviteEmailUnavailableException ex) {
            var next = email.unavailableAt(Instant.now());
            queue.save(next);
            log.warn("Invite email not sent [inviteId={}, attempt={}, status={}, nextAttemptAt={}, reason={}]",
                    email.getInviteId(), next.getAttempts(), next.getStatus(), next.getNextAttemptAt(), ex.getMessage());
        } finally {
            TenantContext.clear();
        }
    }
}
