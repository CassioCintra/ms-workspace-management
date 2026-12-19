package io.github.cassiocintra.workspace_management.adapter.out.persistence.application;

import io.github.cassiocintra.workspace_management.adapter.out.persistence.entity.ApplicationEntity;
import io.github.cassiocintra.workspace_management.application.port.out.ApplicationRepository;
import io.github.cassiocintra.workspace_management.domain.application.Application;
import io.github.cassiocintra.workspace_management.domain.exception.ApplicationNameAlreadyExistsException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class ApplicationPersistenceAdapter implements ApplicationRepository {

    private static final String ACTIVE_NAME_INDEX = "applications_active_name";

    private final ApplicationJpaRepository jpaRepository;

    @Override
    public Application save(Application application) {
        try {
            return jpaRepository.saveAndFlush(ApplicationEntity.from(application)).toDomain();
        } catch (DataIntegrityViolationException ex) {
            if (String.valueOf(ex.getMostSpecificCause().getMessage()).contains(ACTIVE_NAME_INDEX)) {
                throw ApplicationNameAlreadyExistsException.alreadyExists(application.getName());
            }
            throw ex;
        }
    }

    @Override
    public Optional<Application> findActive(UUID workspaceId, UUID id) {
        return jpaRepository.findByWorkspaceIdAndIdAndRevokedAtIsNull(workspaceId, id).map(ApplicationEntity::toDomain);
    }

    @Override
    public List<Application> findAllActive(UUID workspaceId) {
        return jpaRepository.findAllByWorkspaceIdAndRevokedAtIsNullOrderByCreatedAtDesc(workspaceId)
                .stream().map(ApplicationEntity::toDomain).toList();
    }
}
