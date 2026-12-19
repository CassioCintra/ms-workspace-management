package io.github.cassiocintra.workspace_management.domain.exception;

import java.util.UUID;

public class InviteNotPendingException extends RuntimeException {

    private InviteNotPendingException(String message) {
        super(message);
    }

    public static InviteNotPendingException notPending(UUID id) {
        return new InviteNotPendingException("Invite is not pending: " + id);
    }
}
