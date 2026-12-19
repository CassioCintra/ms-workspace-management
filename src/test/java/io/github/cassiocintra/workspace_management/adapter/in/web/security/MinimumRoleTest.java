package io.github.cassiocintra.workspace_management.adapter.in.web.security;

import io.github.cassiocintra.workspace_management.adapter.in.web.config.MethodSecurityConfig;
import io.github.cassiocintra.workspace_management.adapter.in.web.GlobalExceptionHandler;
import io.github.cassiocintra.workspace_management.adapter.in.web.config.SecurityConfig;
import io.github.cassiocintra.workspace_management.adapter.in.web.filter.CorrelatorFilter;
import io.github.cassiocintra.workspace_management.adapter.in.web.filter.TenantExtractorFilter;
import io.github.cassiocintra.workspace_management.adapter.in.web.filter.WorkspaceMembershipFilter;
import io.github.cassiocintra.workspace_management.application.port.in.AcceptInviteUseCase;
import io.github.cassiocintra.workspace_management.application.port.in.ApplicationUseCase;
import io.github.cassiocintra.workspace_management.application.port.in.CheckWorkspaceMembershipUseCase;
import io.github.cassiocintra.workspace_management.application.port.in.InviteUseCase;
import io.github.cassiocintra.workspace_management.application.port.in.WorkspaceUseCase;
import io.github.cassiocintra.workspace_management.domain.exception.LastAdminException;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest
@WithMockUser
@Import({SecurityConfig.class, MethodSecurityConfig.class, GlobalExceptionHandler.class, CorrelatorFilter.class, TenantExtractorFilter.class, WorkspaceMembershipFilter.class})
class MinimumRoleTest {

    private static final Set<String> OPEN_TO_MEMBERS = Set.of("/workspaces/{id}/access");

    @Autowired MockMvc mockMvc;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;

    @MockitoBean WorkspaceUseCase workspaceUseCase;
    @MockitoBean ApplicationUseCase applicationUseCase;
    @MockitoBean InviteUseCase inviteUseCase;
    @MockitoBean AcceptInviteUseCase acceptInviteUseCase;
    @MockitoBean CheckWorkspaceMembershipUseCase checkMembership;

    private final UUID workspaceId = UUID.randomUUID();

    private void memberWith(WorkspaceRole role) {
        when(checkMembership.findRole(any(), any())).thenReturn(Optional.of(role));
    }

    @ParameterizedTest
    @EnumSource(value = WorkspaceRole.class, names = {"EDITOR", "VIEWER"})
    void shouldReturn403WhenRoleIsBelowMinimum(WorkspaceRole role) throws Exception {
        memberWith(role);

        mockMvc.perform(delete("/workspaces/{id}/members/u2", workspaceId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        mockMvc.perform(patch("/workspaces/{id}/members/u2/role", workspaceId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(workspaceUseCase);
    }

    @Test
    void shouldAllowWhenRoleIsMinimum() throws Exception {
        memberWith(WorkspaceRole.ADMIN);

        mockMvc.perform(delete("/workspaces/{id}/members/u2", workspaceId)).andExpect(status().isNoContent());

        verify(workspaceUseCase).removeMember(any());
    }

    @Test
    void shouldAllowAnyMemberWhenRouteHasNoMinimumRole() throws Exception {
        memberWith(WorkspaceRole.VIEWER);

        mockMvc.perform(get("/workspaces/{id}/members", workspaceId)).andExpect(status().isOk());
    }

    @Test
    void shouldReturn409WhenWorkspaceWouldLoseItsLastAdmin() throws Exception {
        memberWith(WorkspaceRole.ADMIN);
        doThrow(LastAdminException.required()).when(workspaceUseCase).removeMember(any());

        mockMvc.perform(delete("/workspaces/{id}/members/u1", workspaceId)).andExpect(status().isConflict());
    }

    @Test
    void shouldDeclareMinimumRoleOnEveryWriteRouteOfAWorkspace() {
        Set<String> unprotected = mappings.getHandlerMethods().entrySet().stream()
                .filter(e -> e.getKey().getMethodsCondition().getMethods().stream().anyMatch(m -> m != RequestMethod.GET))
                .filter(e -> !e.getValue().hasMethodAnnotation(MinimumRole.class))
                .flatMap(e -> e.getKey().getPatternValues().stream())
                .filter(path -> path.startsWith("/workspaces/"))
                .collect(Collectors.toSet());

        assertThat(unprotected).isEqualTo(OPEN_TO_MEMBERS);
    }
}
