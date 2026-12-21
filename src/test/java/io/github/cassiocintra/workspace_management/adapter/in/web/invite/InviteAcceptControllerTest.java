package io.github.cassiocintra.workspace_management.adapter.in.web.invite;

import io.github.cassiocintra.workspace_management.adapter.in.web.GlobalExceptionHandler;
import io.github.cassiocintra.workspace_management.adapter.in.web.config.MethodSecurityConfig;
import io.github.cassiocintra.workspace_management.adapter.in.web.config.SecurityConfig;
import io.github.cassiocintra.workspace_management.adapter.in.web.filter.CorrelatorFilter;
import io.github.cassiocintra.workspace_management.adapter.in.web.filter.TenantExtractorFilter;
import io.github.cassiocintra.workspace_management.adapter.in.web.filter.WorkspaceMembershipFilter;
import io.github.cassiocintra.workspace_management.application.port.in.AcceptInviteUseCase;
import io.github.cassiocintra.workspace_management.application.port.in.CheckWorkspaceMembershipUseCase;
import io.github.cassiocintra.workspace_management.application.port.in.InviteUseCase;
import io.github.cassiocintra.workspace_management.application.port.in.InviteUseCase.InviteInfo;
import io.github.cassiocintra.workspace_management.domain.exception.InviteTokenNotFoundException;
import io.github.cassiocintra.workspace_management.domain.invite.InviteStatus;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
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

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InviteAcceptController.class)
@Import({SecurityConfig.class, MethodSecurityConfig.class, GlobalExceptionHandler.class, CorrelatorFilter.class, TenantExtractorFilter.class, WorkspaceMembershipFilter.class})
class InviteAcceptControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    InviteUseCase inviteUseCase;

    @MockitoBean
    AcceptInviteUseCase acceptInviteUseCase;

    @MockitoBean
    CheckWorkspaceMembershipUseCase checkMembership;

    @Test
    void shouldShowTheInviteWithoutLoginWhenTheTokenComesInTheBody() throws Exception {
        var expiresAt = Instant.parse("2026-12-24T12:00:00Z");
        when(inviteUseCase.getInviteInfo("token-1")).thenReturn(new InviteInfo(
                "bob@example.com", "Acme", WorkspaceRole.EDITOR, expiresAt, InviteStatus.PENDING, "Ana Lima"));

        mockMvc.perform(post("/invites/info")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\": \"token-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("bob@example.com"))
                .andExpect(jsonPath("$.workspaceName").value("Acme"))
                .andExpect(jsonPath("$.role").value("EDITOR"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.invitedBy").value("Ana Lima"));
    }

    @Test
    void shouldAnswer404ForAnUnknownToken() throws Exception {
        when(inviteUseCase.getInviteInfo("unknown")).thenThrow(InviteTokenNotFoundException.notFound());

        mockMvc.perform(post("/invites/info")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\": \"unknown\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldRefuseAnInviteLookupWithoutToken() throws Exception {
        mockMvc.perform(post("/invites/info")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\": \"\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(inviteUseCase);
    }

    @Test
    void shouldNoLongerServeTheTokenInThePath() throws Exception {
        mockMvc.perform(get("/invites/token-1/info"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(inviteUseCase);
    }

    @Test
    @WithMockUser("bob")
    void shouldAnswerTheWorkspaceOfTheAcceptedInvite() throws Exception {
        var workspaceId = UUID.randomUUID();
        when(acceptInviteUseCase.acceptInvite(new AcceptInviteUseCase.AcceptInviteCommand("token-1"))).thenReturn(workspaceId);

        mockMvc.perform(post("/invites/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\": \"token-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workspaceId").value(workspaceId.toString()));
    }

    @Test
    void shouldAskForLoginToAccept() throws Exception {
        mockMvc.perform(post("/invites/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\": \"token-1\"}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(acceptInviteUseCase);
    }
}
