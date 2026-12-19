package io.github.cassiocintra.workspace_management.adapter.in.web.workspace;

import io.github.cassiocintra.workspace_management.adapter.in.web.response.UserRoleResponse;
import io.github.cassiocintra.workspace_management.adapter.in.web.response.UserWorkspaceResponse;
import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.application.port.in.WorkspaceUseCase;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class UserWorkspaceController {

    private final WorkspaceUseCase workspaceUseCase;

    public UserWorkspaceController(WorkspaceUseCase workspaceUseCase) {
        this.workspaceUseCase = workspaceUseCase;
    }

    @GetMapping("/me/workspaces")
    public List<UserWorkspaceResponse> listUserWorkspaces() {
        return workspaceUseCase.listUserWorkspaces(TenantContext.getUserId()).stream()
                .map(UserWorkspaceResponse::from)
                .toList();
    }

    @GetMapping("/workspaces/{id}/me")
    public UserRoleResponse getUserRole(@PathVariable UUID id) {
        return new UserRoleResponse(id, TenantContext.getWorkspaceRole());
    }

    @PostMapping("/workspaces/{id}/access")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void registerAccess(@PathVariable UUID id) {
        workspaceUseCase.registerAccess(id, TenantContext.getUserId());
    }
}
