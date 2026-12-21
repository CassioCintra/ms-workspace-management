package io.github.cassiocintra.workspace_management.adapter.in.web.workspace;

import io.github.cassiocintra.workspace_management.adapter.in.web.config.MethodSecurityConfig;
import java.util.Optional;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import io.github.cassiocintra.workspace_management.domain.exception.InviteNotPendingException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteNotFoundException;
import java.util.List;
import io.github.cassiocintra.workspace_management.adapter.in.web.config.SecurityConfig;
import io.github.cassiocintra.workspace_management.adapter.in.web.GlobalExceptionHandler;
import io.github.cassiocintra.workspace_management.adapter.in.web.filter.CorrelatorFilter;
import io.github.cassiocintra.workspace_management.adapter.in.web.filter.TenantExtractorFilter;
import io.github.cassiocintra.workspace_management.adapter.in.web.filter.WorkspaceMembershipFilter;
import io.github.cassiocintra.workspace_management.adapter.in.web.request.CreateInviteRequest;
import io.github.cassiocintra.workspace_management.application.port.in.CheckWorkspaceMembershipUseCase;
import io.github.cassiocintra.workspace_management.application.port.in.InviteUseCase;
import io.github.cassiocintra.workspace_management.application.port.in.InviteUseCase.PendingInvite;
import io.github.cassiocintra.workspace_management.domain.invite.Invite;
import io.github.cassiocintra.workspace_management.domain.invite.InviteEmail;
import io.github.cassiocintra.workspace_management.domain.invite.InviteStatus;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import io.github.cassiocintra.workspace_management.domain.exception.InviteAlreadyPendingException;
import io.github.cassiocintra.workspace_management.domain.exception.WorkspaceNotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(InviteController.class)
@Import({SecurityConfig.class, MethodSecurityConfig.class, GlobalExceptionHandler.class, CorrelatorFilter.class, TenantExtractorFilter.class, WorkspaceMembershipFilter.class})
class InviteControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    InviteUseCase inviteUseCase;

    @MockitoBean
    CheckWorkspaceMembershipUseCase checkMembership;

    @BeforeEach
    void setUp() {
        when(checkMembership.findRole(any(), any())).thenReturn(Optional.of(WorkspaceRole.ADMIN));
    }

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private Invite invite() {
        return Invite.builder()
                .id(UUID.randomUUID())
                .email("bob@example.com")
                .role(WorkspaceRole.EDITOR)
                .token(UUID.randomUUID().toString())
                .status(InviteStatus.PENDING)
                .expiresAt(Instant.now().plusSeconds(259200))
                .createdAt(Instant.now())
                .invitedBy("Ana Lima")
                .build();
    }

    private PendingInvite sending(Invite invite) {
        return new PendingInvite(invite, InviteEmail.queued(invite.getId(), UUID.randomUUID(), "Ana Lima", Instant.now()));
    }

    @Test
    @WithMockUser
    void shouldCreateInviteAndReturn201() throws Exception {
        when(inviteUseCase.createInvite(any())).thenReturn(sending(invite()));

        mockMvc.perform(post("/workspaces/{id}/invites", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateInviteRequest("bob@example.com", WorkspaceRole.EDITOR))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("bob@example.com"))
                .andExpect(jsonPath("$.role").value("EDITOR"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.emailStatus").value("SENDING"));
    }

    @Test
    @WithMockUser
    void shouldReturn404WhenWorkspaceNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        when(inviteUseCase.createInvite(any())).thenThrow(WorkspaceNotFoundException.notFound(id));

        mockMvc.perform(post("/workspaces/{id}/invites", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateInviteRequest("bob@example.com", WorkspaceRole.EDITOR))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @WithMockUser
    void shouldReturn409WhenPendingInviteExists() throws Exception {
        when(inviteUseCase.createInvite(any()))
                .thenThrow(InviteAlreadyPendingException.alreadyPending());

        mockMvc.perform(post("/workspaces/{id}/invites", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateInviteRequest("bob@example.com", WorkspaceRole.EDITOR))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @WithMockUser
    void shouldListPendingInvitesWithoutExposingToken() throws Exception {
        UUID id = UUID.randomUUID();
        var invite = invite();
        when(inviteUseCase.listPendingInvites(id))
                .thenReturn(List.of(new PendingInvite(invite, sending(invite).email().rejected())));

        mockMvc.perform(get("/workspaces/{id}/invites", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("bob@example.com"))
                .andExpect(jsonPath("$[0].expiresAt").exists())
                .andExpect(jsonPath("$[0].invitedBy").value("Ana Lima"))
                .andExpect(jsonPath("$[0].token").doesNotExist())
                .andExpect(jsonPath("$[0].emailStatus").value("FAILED"))
                .andExpect(jsonPath("$[0].emailFailure").value("REJECTED"));
    }

    @Test
    @WithMockUser
    void shouldResendInviteAndReturn200() throws Exception {
        UUID id = UUID.randomUUID();
        Invite invite = invite();
        when(inviteUseCase.resendInvite(id, invite.getId())).thenReturn(sending(invite));

        mockMvc.perform(post("/workspaces/{id}/invites/{inviteId}/resend", id, invite.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(invite.getId().toString()));
    }

    @Test
    @WithMockUser
    void shouldReturn409WhenResendingInviteThatIsNotPending() throws Exception {
        UUID inviteId = UUID.randomUUID();
        when(inviteUseCase.resendInvite(any(), any())).thenThrow(InviteNotPendingException.notPending(inviteId));

        mockMvc.perform(post("/workspaces/{id}/invites/{inviteId}/resend", UUID.randomUUID(), inviteId))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser
    void shouldRevokeInviteAndReturn204() throws Exception {
        UUID id = UUID.randomUUID();
        UUID inviteId = UUID.randomUUID();

        mockMvc.perform(delete("/workspaces/{id}/invites/{inviteId}", id, inviteId))
                .andExpect(status().isNoContent());

        verify(inviteUseCase).revokeInvite(id, inviteId);
    }

    @Test
    @WithMockUser
    void shouldReturn404WhenRevokingUnknownInvite() throws Exception {
        UUID inviteId = UUID.randomUUID();
        doThrow(InviteNotFoundException.notFound(inviteId)).when(inviteUseCase).revokeInvite(any(), any());

        mockMvc.perform(delete("/workspaces/{id}/invites/{inviteId}", UUID.randomUUID(), inviteId))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser
    void shouldListInvitePastItsExpirationAsExpired() throws Exception {
        UUID id = UUID.randomUUID();
        when(inviteUseCase.listPendingInvites(id)).thenReturn(List.of(sending(invite().renewUntil(Instant.now().minusSeconds(60)))));

        mockMvc.perform(get("/workspaces/{id}/invites", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("EXPIRED"));
    }
}
