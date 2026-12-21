package io.github.cassiocintra.workspace_management.adapter.out.mail;

import io.github.cassiocintra.workspace_management.domain.invite.Invite;
import io.github.cassiocintra.workspace_management.domain.invite.InviteStatus;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InviteMailAdapterTest {

    @Test
    void shouldKeepTheTokenOutOfThePathOfTheLink() throws Exception {
        var mailSender = mock(JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        var adapter = new InviteMailAdapter(mailSender);
        ReflectionTestUtils.setField(adapter, "frontendUrl", "http://app.example.com");
        ReflectionTestUtils.setField(adapter, "from", "Switchboard <no-reply@example.com>");
        var invite = Invite.builder()
                .id(UUID.randomUUID())
                .email("bob@example.com")
                .role(WorkspaceRole.EDITOR)
                .token("token-1")
                .status(InviteStatus.PENDING)
                .expiresAt(Instant.now().plusSeconds(259200))
                .createdAt(Instant.now())
                .build();

        adapter.sendInvite(invite, "Acme", "Ana Lima");

        var sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        var html = (String) sent.getValue().getContent();
        assertThat(html).contains("http://app.example.com/invites#token-1").doesNotContain("/invites/token-1");
    }
}
