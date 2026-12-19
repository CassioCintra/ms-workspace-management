package io.github.cassiocintra.workspace_management.domain.exception;

import java.util.UUID;

public class ApplicationNotFoundException extends RuntimeException {

    private ApplicationNotFoundException(String message) {
        super(message);
    }

    public static ApplicationNotFoundException notFound(UUID id) {
        return new ApplicationNotFoundException("Application not found: " + id);
    }
}
