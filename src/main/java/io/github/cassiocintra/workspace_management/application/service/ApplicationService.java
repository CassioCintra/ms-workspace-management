package io.github.cassiocintra.workspace_management.application.service;

import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.application.port.in.ApplicationUseCase;
import io.github.cassiocintra.workspace_management.application.port.out.ApplicationClients;
import io.github.cassiocintra.workspace_management.application.port.out.ApplicationRepository;
import io.github.cassiocintra.workspace_management.application.port.out.EventPublisher;
import io.github.cassiocintra.workspace_management.application.port.out.FlagReadAccess;
import io.github.cassiocintra.workspace_management.domain.application.Application;
import io.github.cassiocintra.workspace_management.domain.event.WorkspaceAction;
import io.github.cassiocintra.workspace_management.domain.exception.ApplicationNotFoundException;
import io.github.cassiocintra.workspace_management.domain.exception.ServiceUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class ApplicationService implements ApplicationUseCase {

    private final ApplicationRepository applicationRepository;
    private final ApplicationClients applicationClients;
    private final FlagReadAccess flagReadAccess;
    private final EventPublisher eventPublisher;

    @Override
    public ApplicationCredentials create(CreateApplicationCommand command) {
        Application application = applicationRepository.save(Application.create(
                command.workspaceId(), command.name().strip(), command.createdBy(), Instant.now()));
        flagReadAccess.grant(command.workspaceId());
        String clientSecret = createClient(application);
        publish(WorkspaceAction.APPLICATION_CREATED, application, command.createdBy());
        log.debug("Application created [workspaceId={}, clientId={}, createdBy={}]",
                command.workspaceId(), application.getClientId(), command.createdBy());
        return new ApplicationCredentials(application, clientSecret);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Application> listActive(UUID workspaceId) {
        return applicationRepository.findAllActive(workspaceId);
    }

    @Override
    public ApplicationCredentials renewSecret(UUID workspaceId, UUID applicationId) {
        Application application = requireActive(workspaceId, applicationId);
        String clientSecret = applicationClients.renewSecret(application);
        publish(WorkspaceAction.APPLICATION_SECRET_RENEWED, application, TenantContext.getUserId());
        log.debug("Application secret renewed [workspaceId={}, clientId={}]", workspaceId, application.getClientId());
        return new ApplicationCredentials(application, clientSecret);
    }

    @Override
    public void revoke(UUID workspaceId, UUID applicationId) {
        Application application = requireActive(workspaceId, applicationId);
        applicationRepository.save(application.revoke(Instant.now()));
        applicationClients.revoke(application);
        publish(WorkspaceAction.APPLICATION_REVOKED, application, TenantContext.getUserId());
        log.debug("Application revoked [workspaceId={}, clientId={}]", workspaceId, application.getClientId());
    }

    private void publish(WorkspaceAction action, Application application, String actorId) {
        eventPublisher.publish(action, application.getWorkspaceId(), actorId, application.getId().toString(),
                Map.of("name", application.getName(), "clientId", application.getClientId()));
    }

    private String createClient(Application application) {
        try {
            return applicationClients.create(application);
        } catch (ServiceUnavailableException ex) {
            discardClient(application);
            throw ex;
        }
    }

    private void discardClient(Application application) {
        try {
            applicationClients.revoke(application);
        } catch (ServiceUnavailableException ex) {
            log.warn("Client may have been left behind [clientId={}]", application.getClientId());
        }
    }

    private Application requireActive(UUID workspaceId, UUID applicationId) {
        return applicationRepository.findActive(workspaceId, applicationId)
                .orElseThrow(() -> ApplicationNotFoundException.notFound(applicationId));
    }
}
