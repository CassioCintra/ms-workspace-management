package io.github.cassiocintra.workspace_management.adapter.in.web.workspace;

import io.github.cassiocintra.workspace_management.adapter.in.web.request.CreateApplicationRequest;
import io.github.cassiocintra.workspace_management.adapter.in.web.response.ApplicationCredentialsResponse;
import io.github.cassiocintra.workspace_management.adapter.in.web.response.ApplicationResponse;
import io.github.cassiocintra.workspace_management.adapter.in.web.security.MinimumRole;
import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.application.port.in.ApplicationUseCase;
import io.github.cassiocintra.workspace_management.application.port.in.ApplicationUseCase.CreateApplicationCommand;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/workspaces/{id}/applications")
@RequiredArgsConstructor
public class ApplicationController {

    private final ApplicationUseCase applicationUseCase;

    @MinimumRole(WorkspaceRole.ADMIN)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationCredentialsResponse createApplication(@PathVariable UUID id,
                                                            @Valid @RequestBody CreateApplicationRequest request) {
        log.info("Creating application [workspaceId={}, name={}]", id, request.name());
        ApplicationCredentialsResponse response = ApplicationCredentialsResponse.from(applicationUseCase.create(
                new CreateApplicationCommand(id, request.name(), TenantContext.getUserId())));
        log.info("Application created [workspaceId={}, clientId={}]", id, response.clientId());
        return response;
    }

    @MinimumRole(WorkspaceRole.ADMIN)
    @GetMapping
    public List<ApplicationResponse> listApplications(@PathVariable UUID id) {
        log.debug("Listing applications [workspaceId={}]", id);
        return applicationUseCase.listActive(id).stream().map(ApplicationResponse::from).toList();
    }

    @MinimumRole(WorkspaceRole.ADMIN)
    @PostMapping("/{applicationId}/secret")
    public ApplicationCredentialsResponse renewSecret(@PathVariable UUID id, @PathVariable UUID applicationId) {
        log.info("Renewing application secret [workspaceId={}, applicationId={}]", id, applicationId);
        ApplicationCredentialsResponse response =
                ApplicationCredentialsResponse.from(applicationUseCase.renewSecret(id, applicationId));
        log.info("Application secret renewed [workspaceId={}, applicationId={}]", id, applicationId);
        return response;
    }

    @MinimumRole(WorkspaceRole.ADMIN)
    @DeleteMapping("/{applicationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeApplication(@PathVariable UUID id, @PathVariable UUID applicationId) {
        log.info("Revoking application [workspaceId={}, applicationId={}]", id, applicationId);
        applicationUseCase.revoke(id, applicationId);
        log.info("Application revoked [workspaceId={}, applicationId={}]", id, applicationId);
    }
}
