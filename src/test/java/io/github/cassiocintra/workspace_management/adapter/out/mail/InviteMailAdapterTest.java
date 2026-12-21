package io.github.cassiocintra.workspace_management.adapter.out.mail;

import io.github.cassiocintra.workspace_management.domain.invite.Invite;
import io.github.cassiocintra.workspace_management.domain.invite.InviteStatus;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import io.github.cassiocintra.workspace_management.domain.exception.InviteEmailRejectedException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteEmailUnavailableException;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InviteMailAdapterTest {

    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private final Invite invite = Invite.builder()
            .id(UUID.randomUUID())
            .email("bob@example.com")
            .role(WorkspaceRole.EDITOR)
            .token("token-1")
            .status(InviteStatus.PENDING)
            .expiresAt(Instant.now().plusSeconds(259200))
            .createdAt(Instant.now())
            .build();

    private InviteMailAdapter adapter() throws Exception {
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        var adapter = new InviteMailAdapter(mailSender);
        ReflectionTestUtils.setField(adapter, "frontendUrl", "http://app.example.com");
        ReflectionTestUtils.setField(adapter, "from", "Switchboard <no-reply@example.com>");
        return adapter;
    }

    @Test
    void shouldCallARefusalOfTheAddressARejection() throws Exception {
        var adapter = adapter();
        var refusal = new SendFailedException("550 You can only send testing emails to your own email address");
        doThrow(new MailSendException("Failed messages", refusal)).when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> adapter.sendInvite(invite, "Acme", "Ana Lima"))
                .isInstanceOf(InviteEmailRejectedException.class)
                .hasMessage("SMTP 550")
                .hasMessageNotContaining("bob@example.com");
    }

    @Test
    void shouldCallARefusalInsideTheFailedMessagesARejection() throws Exception {
        var adapter = adapter();
        var failed = new MailSendException(Map.of(new Object(), new SendFailedException("554 5.7.1 Message rejected")));
        doThrow(failed).when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> adapter.sendInvite(invite, "Acme", "Ana Lima"))
                .isInstanceOf(InviteEmailRejectedException.class)
                .hasMessage("SMTP 554");
    }

    @Test
    void shouldCallATemporaryRefusalAnUnavailability() throws Exception {
        var adapter = adapter();
        var refusal = new SendFailedException("421 Service not available, try again later");
        doThrow(new MailSendException("Failed messages", refusal)).when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> adapter.sendInvite(invite, "Acme", "Ana Lima"))
                .isInstanceOf(InviteEmailUnavailableException.class)
                .hasMessage("SMTP 421");
    }

    @Test
    void shouldCallAConnectionFailureAnUnavailability() throws Exception {
        var adapter = adapter();
        doThrow(new MailSendException("Mail server connection failed", new MessagingException("Connection refused")))
                .when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> adapter.sendInvite(invite, "Acme", "Ana Lima"))
                .isInstanceOf(InviteEmailUnavailableException.class)
                .hasMessage("MailSendException");
    }

    @Test
    void shouldKeepTheTokenOutOfThePathOfTheLink() throws Exception {
        adapter().sendInvite(invite, "Acme", "Ana Lima");

        var sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        var html = (String) sent.getValue().getContent();
        assertThat(html).contains("http://app.example.com/invites#token-1").doesNotContain("/invites/token-1");
    }
}
