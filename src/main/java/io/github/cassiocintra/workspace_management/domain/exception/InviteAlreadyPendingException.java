package io.github.cassiocintra.workspace_management.domain.exception;

public class InviteAlreadyPendingException extends RuntimeException {

    private InviteAlreadyPendingException(String message) {
        super(message);
    }

    public static InviteAlreadyPendingException alreadyPending() {
        return new InviteAlreadyPendingException("A pending invite already exists for this e-mail");
    }
}
