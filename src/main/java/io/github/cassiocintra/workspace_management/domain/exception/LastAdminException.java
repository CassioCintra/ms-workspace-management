package io.github.cassiocintra.workspace_management.domain.exception;

public class LastAdminException extends RuntimeException {

    private LastAdminException(String message) {
        super(message);
    }

    public static LastAdminException required() {
        return new LastAdminException("The workspace must keep at least one ADMIN");
    }
}
