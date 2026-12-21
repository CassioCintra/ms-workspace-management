package io.github.cassiocintra.workspace_management.domain.exception;

public class InviteEmailUnavailableException extends RuntimeException {

    public InviteEmailUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
