package io.github.cassiocintra.workspace_management.domain.exception;

public class ApplicationNameAlreadyExistsException extends RuntimeException {

    private ApplicationNameAlreadyExistsException(String message) {
        super(message);
    }

    public static ApplicationNameAlreadyExistsException alreadyExists(String name) {
        return new ApplicationNameAlreadyExistsException("An active application already has this name: " + name);
    }
}
