package io.github.cassiocintra.workspace_management.application.service;

import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.application.port.in.ApplicationUseCase.CreateApplicationCommand;
import io.github.cassiocintra.workspace_management.application.port.out.ApplicationClients;
import io.github.cassiocintra.workspace_management.application.port.out.ApplicationRepository;
import io.github.cassiocintra.workspace_management.application.port.out.EventPublisher;
import io.github.cassiocintra.workspace_management.application.port.out.FlagReadAccess;
import io.github.cassiocintra.workspace_management.domain.application.Application;
import io.github.cassiocintra.workspace_management.domain.event.WorkspaceAction;
import io.github.cassiocintra.workspace_management.domain.exception.ServiceUnavailableException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {

    private static final UUID WORKSPACE = UUID.randomUUID();

    @Mock private ApplicationRepository applicationRepository;
    @Mock private ApplicationClients applicationClients;
    @Mock private FlagReadAccess flagReadAccess;
    @Mock private EventPublisher eventPublisher;

    @InjectMocks
    private ApplicationService service;

    private final Application application = Application.create(WORKSPACE, "Checkout", "ana", Instant.now());

    @BeforeEach
    void setUp() {
        TenantContext.setUserId("ana");
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void shouldPublishTheCreationWithoutTheSecret() {
        when(applicationRepository.save(any())).thenReturn(application);
        when(applicationClients.create(application)).thenReturn("top-secret");

        service.create(new CreateApplicationCommand(WORKSPACE, "Checkout", "ana"));

        verifyPublished(WorkspaceAction.APPLICATION_CREATED);
    }

    @Test
    void shouldPublishNothingWhenTheClientIsNotCreated() {
        when(applicationRepository.save(any())).thenReturn(application);
        when(applicationClients.create(application)).thenThrow(ServiceUnavailableException.unavailable("ms-auth", null));

        assertThatThrownBy(() -> service.create(new CreateApplicationCommand(WORKSPACE, "Checkout", "ana")))
                .isInstanceOf(ServiceUnavailableException.class);

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void shouldPublishTheRenewalWithoutTheSecret() {
        when(applicationRepository.findActive(WORKSPACE, application.getId())).thenReturn(Optional.of(application));
        when(applicationClients.renewSecret(application)).thenReturn("top-secret");

        service.renewSecret(WORKSPACE, application.getId());

        verifyPublished(WorkspaceAction.APPLICATION_SECRET_RENEWED);
    }

    @Test
    void shouldPublishTheRevocation() {
        when(applicationRepository.findActive(WORKSPACE, application.getId())).thenReturn(Optional.of(application));

        service.revoke(WORKSPACE, application.getId());

        verifyPublished(WorkspaceAction.APPLICATION_REVOKED);
    }

    private void verifyPublished(WorkspaceAction action) {
        verify(eventPublisher).publish(action, WORKSPACE, "ana", application.getId().toString(),
                Map.of("name", "Checkout", "clientId", application.getClientId()));
    }
}
