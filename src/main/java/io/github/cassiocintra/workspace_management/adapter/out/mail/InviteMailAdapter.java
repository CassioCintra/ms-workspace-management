package io.github.cassiocintra.workspace_management.adapter.out.mail;

import io.github.cassiocintra.workspace_management.application.port.out.EmailPort;
import io.github.cassiocintra.workspace_management.domain.invite.Invite;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import io.github.cassiocintra.workspace_management.domain.exception.InviteEmailRejectedException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteEmailUnavailableException;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.regex.Pattern;
import java.util.Arrays;
import java.util.stream.Collectors;

@Component
public class InviteMailAdapter implements EmailPort {

    private static final Pattern SMTP_REPLY = Pattern.compile("([2-5]\\d\\d)[ -]");

    private final JavaMailSender mailSender;
    private final String template;

    @Value("${users.invite.frontend-url}")
    private String frontendUrl;

    @Value("${users.mail.from}")
    private String from;

    public InviteMailAdapter(JavaMailSender mailSender) throws IOException {
        this.mailSender = mailSender;
        this.template = new ClassPathResource("templates/email/invite.html")
                .getContentAsString(StandardCharsets.UTF_8);
    }

    @Override
    public void sendInvite(Invite invite, String workspaceName, String inviterName) {
        try {
            String html = template
                    .replace("{{workspaceName}}", workspaceName)
                    .replace("{{inviterName}}", inviterName != null ? inviterName : "Alguém")
                    .replace("{{inviterInitials}}", initials(inviterName))
                    .replace("{{roleLabel}}", roleLabel(invite.getRole()))
                    .replace("{{expiresIn}}", expiresIn(invite.getExpiresAt()))
                    .replace("{{acceptUrl}}", frontendUrl + "/invites#" + invite.getToken())
                    .replace("{{sdkGuideUrl}}", frontendUrl);

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(from);
            helper.setTo(invite.getEmail());
            helper.setSubject("Você foi convidado para o " + workspaceName);
            helper.setText(html, true);
            mailSender.send(message);
        } catch (MailException | MessagingException e) {
            throw classified(e);
        }
    }

    private static RuntimeException classified(Exception error) {
        var code = smtpCodeOf(error);
        var reason = code > 0 ? "SMTP " + code : error.getClass().getSimpleName();
        if (code >= 500) {
            return new InviteEmailRejectedException(reason, error);
        }
        return new InviteEmailUnavailableException(reason, error);
    }

    private static int smtpCodeOf(Throwable error) {
        var pending = new ArrayDeque<Throwable>();
        pending.add(error);
        var seen = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        while (!pending.isEmpty()) {
            var current = pending.poll();
            if (!seen.add(current)) continue;
            if (current instanceof SendFailedException && current.getMessage() != null) {
                var reply = SMTP_REPLY.matcher(current.getMessage().strip());
                if (reply.lookingAt()) return Integer.parseInt(reply.group(1));
            }
            if (current instanceof MailSendException send) pending.addAll(send.getFailedMessages().values().stream()
                    .filter(Throwable.class::isInstance).map(Throwable.class::cast).toList());
            if (current instanceof MessagingException messaging && messaging.getNextException() != null) {
                pending.add(messaging.getNextException());
            }
            if (current.getCause() != null) pending.add(current.getCause());
        }
        return 0;
    }

    private String initials(String name) {
        if (name == null || name.isBlank()) return "?";
        return Arrays.stream(name.trim().split("\\s+"))
                .filter(w -> !w.isEmpty())
                .limit(2)
                .map(w -> String.valueOf(w.charAt(0)).toUpperCase())
                .collect(Collectors.joining());
    }

    private String roleLabel(WorkspaceRole role) {
        return switch (role) {
            case ADMIN -> "Admin";
            case EDITOR -> "Editor";
            case VIEWER -> "Visualizador";
        };
    }

    private String expiresIn(Instant expiresAt) {
        long hours = ChronoUnit.HOURS.between(Instant.now(), expiresAt);
        if (hours < 24) return hours + " hora" + (hours == 1 ? "" : "s");
        long days = hours / 24;
        return days + " dia" + (days == 1 ? "" : "s");
    }
}
