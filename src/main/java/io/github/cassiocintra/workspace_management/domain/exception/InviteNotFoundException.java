package io.github.cassiocintra.workspace_management.domain.exception;

import java.util.UUID;

public class InviteNotFoundException extends RuntimeException {

    private InviteNotFoundException(String message) {
        super(message);
    }

    public static InviteNotFoundException notFound(UUID id) {
        return new InviteNotFoundException("Invite not found: " + id);
    }
}
