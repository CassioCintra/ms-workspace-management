package io.github.cassiocintra.workspace_management;

import com.jayway.jsonpath.JsonPath;
import io.github.cassiocintra.workspace_management.application.port.in.SendInviteEmailsUseCase;
import io.github.cassiocintra.workspace_management.application.port.out.EmailPort;
import io.github.cassiocintra.workspace_management.application.port.out.InviteEmailQueue;
import io.github.cassiocintra.workspace_management.domain.exception.InviteEmailRejectedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "users.mail.queue-interval=1h")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@Import(TestcontainersConfiguration.class)
class InviteEmailDeliveryTest {

    private final UUID workspace = UUID.randomUUID();

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired TransactionTemplate transaction;
    @Autowired InviteEmailQueue queue;
    @Autowired SendInviteEmailsUseCase sendInviteEmails;
    @MockitoBean JwtDecoder jwtDecoder;
    @MockitoBean EmailPort emailPort;

    @BeforeEach
    void createWorkspace() {
        jdbcTemplate.update("DELETE FROM invite_emails");
        when(jwtDecoder.decode(anyString())).thenAnswer(call -> Jwt.withTokenValue(call.getArgument(0))
                .header("alg", "none").subject(call.getArgument(0)).claim("name", "Ana Lima").build());
        jdbcTemplate.update("INSERT INTO workspaces (id, name, slug, owner_id) VALUES (?, 'Acme', ?, 'ana')", workspace, "acme-" + workspace);
        jdbcTemplate.update("INSERT INTO workspace_members (workspace_id, user_id, role) VALUES (?, 'ana', 'ADMIN')", workspace);
    }

    private String invite(String email) throws Exception {
        var body = mockMvc.perform(post("/workspaces/{id}/invites", workspace)
                        .header("Authorization", "Bearer ana")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"role\":\"EDITOR\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.emailStatus").value("SENDING"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private void listShows(String status, String failure) throws Exception {
        mockMvc.perform(get("/workspaces/{id}/invites", workspace).header("Authorization", "Bearer ana"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].emailStatus").value(status))
                .andExpect(failure == null ? jsonPath("$[0].emailFailure").doesNotExist()
                        : jsonPath("$[0].emailFailure").value(failure));
    }

    @Test
    void shouldSendTheInviteInTheBackground() throws Exception {
        var id = invite("bob@example.com");
        listShows("SENDING", null);

        assertThat(sendInviteEmails.sendDue()).isEqualTo(1);

        verify(emailPort).sendInvite(any(), any(), any());
        listShows("SENT", null);
        assertThat(sendInviteEmails.sendDue()).isZero();
        assertThat(id).isNotBlank();
    }

    @Test
    void shouldShowARejectionAndQueueItAgainOnResend() throws Exception {
        var id = invite("bob@example.com");
        doThrow(new InviteEmailRejectedException("SMTP 550", null)).when(emailPort).sendInvite(any(), any(), any());

        sendInviteEmails.sendDue();
        listShows("FAILED", "REJECTED");

        mockMvc.perform(post("/workspaces/{id}/invites/{inviteId}/resend", workspace, id)
                        .header("Authorization", "Bearer ana"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailStatus").value("SENDING"));
        listShows("SENDING", null);
        assertThat(jdbcTemplate.queryForObject("SELECT attempts FROM invite_emails WHERE invite_id = ?::uuid",
                Integer.class, id)).isZero();
    }

    @Test
    void shouldNotSendTheEmailOfARevokedInvite() throws Exception {
        var id = invite("bob@example.com");
        mockMvc.perform(delete("/workspaces/{id}/invites/{inviteId}", workspace, id)
                        .header("Authorization", "Bearer ana"))
                .andExpect(status().isNoContent());

        assertThat(sendInviteEmails.sendDue()).isZero();
        verify(emailPort, never()).sendInvite(any(), any(), any());
    }

    @Test
    void shouldLeaveTheEmailsAnotherReplicaIsSendingAndTheOnesNotYetDue() throws Exception {
        var now = invite("bob@example.com");
        var later = invite("carol@example.com");
        jdbcTemplate.update("UPDATE invite_emails SET next_attempt_at = next_attempt_at + INTERVAL '1 minute' WHERE invite_id = ?::uuid",
                later);

        transaction.executeWithoutResult(status -> {
            assertThat(queue.lockDue(Instant.now(), 10)).extracting(email -> email.getInviteId().toString())
                    .containsExactly(now);
            var otherReplica = CompletableFuture.supplyAsync(() ->
                    transaction.execute(other -> queue.lockDue(Instant.now(), 10))).join();
            assertThat(otherReplica).isEmpty();
        });
    }
}
