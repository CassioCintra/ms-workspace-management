package io.github.cassiocintra.workspace_management.adapter.in.web.workspace;

import io.github.cassiocintra.workspace_management.adapter.in.web.config.MethodSecurityConfig;
import java.util.Optional;
import io.github.cassiocintra.workspace_management.adapter.in.web.GlobalExceptionHandler;
import io.github.cassiocintra.workspace_management.adapter.in.web.config.SecurityConfig;
import io.github.cassiocintra.workspace_management.adapter.in.web.filter.CorrelatorFilter;
import io.github.cassiocintra.workspace_management.adapter.in.web.filter.TenantExtractorFilter;
import io.github.cassiocintra.workspace_management.adapter.in.web.filter.WorkspaceMembershipFilter;
import io.github.cassiocintra.workspace_management.application.port.in.CheckWorkspaceMembershipUseCase;
import io.github.cassiocintra.workspace_management.application.port.in.WorkspaceUseCase;
import io.github.cassiocintra.workspace_management.domain.workspace.Workspace;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceMembership;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserWorkspaceController.class)
@Import({SecurityConfig.class, MethodSecurityConfig.class, GlobalExceptionHandler.class, CorrelatorFilter.class, TenantExtractorFilter.class, WorkspaceMembershipFilter.class})
class UserWorkspaceControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    WorkspaceUseCase workspaceUseCase;

    @MockitoBean
    CheckWorkspaceMembershipUseCase checkMembership;

    @MockitoBean
    JwtDecoder jwtDecoder;

    private void authenticateAs(String userId) {
        when(jwtDecoder.decode("token")).thenReturn(Jwt
                .withTokenValue("token").header("alg", "none").subject(userId).build());
    }

    private void authenticateAs(String userId, UUID tokenWorkspaceId) {
        when(jwtDecoder.decode("token")).thenReturn(Jwt
                .withTokenValue("token").header("alg", "none").subject(userId)
                .claim("workspace_id", tokenWorkspaceId.toString()).build());
    }

    @Test
    void shouldListWorkspacesOfAuthenticatedUser() throws Exception {
        authenticateAs("user-1");
        UUID id = UUID.randomUUID();
        when(workspaceUseCase.listUserWorkspaces("user-1")).thenReturn(List.of(WorkspaceMembership.builder()
                .workspace(Workspace.builder().id(id).name("Acme").slug("acme").build())
                .role(WorkspaceRole.EDITOR)
                .lastAccessedAt(Instant.parse("2026-12-19T10:00:00Z"))
                .build()));

        mockMvc.perform(get("/me/workspaces").header("Authorization", "Bearer token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id.toString()))
                .andExpect(jsonPath("$[0].name").value("Acme"))
                .andExpect(jsonPath("$[0].slug").value("acme"))
                .andExpect(jsonPath("$[0].role").value("EDITOR"))
                .andExpect(jsonPath("$[0].lastAccessedAt").value("2026-12-19T10:00:00Z"));
    }

    @Test
    void shouldReturn401WhenListingWorkspacesWithoutToken() throws Exception {
        mockMvc.perform(get("/me/workspaces")).andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRegisterAccessOfAuthenticatedUser() throws Exception {
        authenticateAs("user-1");
        UUID id = UUID.randomUUID();
        when(checkMembership.findRole(id, "user-1")).thenReturn(Optional.of(WorkspaceRole.ADMIN));

        mockMvc.perform(post("/workspaces/{id}/access", id).header("Authorization", "Bearer token"))
                .andExpect(status().isNoContent());

        verify(workspaceUseCase).registerAccess(id, "user-1");
    }

    @Test
    void shouldReturn403WhenRegisteringAccessToWorkspaceOfOthers() throws Exception {
        authenticateAs("user-1");
        when(checkMembership.findRole(any(), any())).thenReturn(Optional.empty());

        mockMvc.perform(post("/workspaces/{id}/access", UUID.randomUUID()).header("Authorization", "Bearer token"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(workspaceUseCase);
    }

    @Test
    void shouldReturnTheRoleOfTheAuthenticatedUserInTheWorkspace() throws Exception {
        authenticateAs("user-1");
        UUID id = UUID.randomUUID();
        when(checkMembership.findRole(id, "user-1")).thenReturn(Optional.of(WorkspaceRole.EDITOR));

        mockMvc.perform(get("/workspaces/{id}/me", id).header("Authorization", "Bearer token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workspaceId").value(id.toString()))
                .andExpect(jsonPath("$.role").value("EDITOR"));
    }

    @Test
    void shouldReturn403WhenAskingForTheRoleInAWorkspaceOfOthers() throws Exception {
        authenticateAs("user-1");
        when(checkMembership.findRole(any(), any())).thenReturn(Optional.empty());

        mockMvc.perform(get("/workspaces/{id}/me", UUID.randomUUID()).header("Authorization", "Bearer token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldAcceptATokenIssuedForTheSameWorkspace() throws Exception {
        UUID id = UUID.randomUUID();
        authenticateAs("user-1", id);
        when(checkMembership.findRole(id, "user-1")).thenReturn(Optional.of(WorkspaceRole.VIEWER));

        mockMvc.perform(get("/workspaces/{id}/me", id).header("Authorization", "Bearer token"))
                .andExpect(status().isOk());
    }

    @Test
    void shouldReturn403WhenTheTokenWasIssuedForAnotherWorkspace() throws Exception {
        authenticateAs("user-1", UUID.randomUUID());
        when(checkMembership.findRole(any(), any())).thenReturn(Optional.of(WorkspaceRole.ADMIN));

        mockMvc.perform(get("/workspaces/{id}/me", UUID.randomUUID()).header("Authorization", "Bearer token"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/workspaces/{id}/access", UUID.randomUUID()).header("Authorization", "Bearer token"))
                .andExpect(status().isForbidden());

        verify(workspaceUseCase, never()).registerAccess(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/workspaces/7A1C0E2E-4D5B-4C8E-9F10-2B3C4D5E6F70/access",
            "/workspaces/%37a1c0e2e-4d5b-4c8e-9f10-2b3c4d5e6f70/access",
            "/%77orkspaces/7a1c0e2e-4d5b-4c8e-9f10-2b3c4d5e6f70/access"})
    void shouldCheckMembershipHoweverTheWorkspacePathIsWritten(String path) throws Exception {
        authenticateAs("user-1");
        when(checkMembership.findRole(any(), any())).thenReturn(Optional.empty());

        mockMvc.perform(post(URI.create(path)).header("Authorization", "Bearer token"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(workspaceUseCase);
    }

    @Test
    void shouldReturn400WhenTheWorkspaceIsNotAUuid() throws Exception {
        authenticateAs("user-1");

        mockMvc.perform(post(URI.create("/workspaces/%207a1c0e2e-4d5b-4c8e-9f10-2b3c4d5e6f70/access"))
                        .header("Authorization", "Bearer token"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(workspaceUseCase);
    }
}
