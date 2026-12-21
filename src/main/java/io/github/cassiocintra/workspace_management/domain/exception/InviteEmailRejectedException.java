package io.github.cassiocintra.workspace_management.domain.exception;

public class InviteEmailRejectedException extends RuntimeException {

    public InviteEmailRejectedException(String message, Throwable cause) {
        super(message, cause);
    }
}
