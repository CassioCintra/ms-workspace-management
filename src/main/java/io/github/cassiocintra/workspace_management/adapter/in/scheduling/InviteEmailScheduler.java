package io.github.cassiocintra.workspace_management.adapter.in.scheduling;

import io.github.cassiocintra.workspace_management.application.port.in.SendInviteEmailsUseCase;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class InviteEmailScheduler {

    private final SendInviteEmailsUseCase sendInviteEmails;

    public InviteEmailScheduler(SendInviteEmailsUseCase sendInviteEmails) {
        this.sendInviteEmails = sendInviteEmails;
    }

    @Scheduled(fixedDelayString = "${users.mail.queue-interval}")
    public void sendDue() {
        sendInviteEmails.sendDue();
    }
}
