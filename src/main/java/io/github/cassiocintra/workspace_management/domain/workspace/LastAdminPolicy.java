package io.github.cassiocintra.workspace_management.domain.workspace;

import io.github.cassiocintra.workspace_management.domain.exception.LastAdminException;

import java.util.List;

/** A workspace must always keep at least one ADMIN. */
public final class LastAdminPolicy {

    private LastAdminPolicy() {}

    public static void requireAnotherAdmin(List<WorkspaceMember> admins, String userId) {
        if (admins.size() == 1 && admins.getFirst().getUserId().equals(userId)) {
            throw LastAdminException.required();
        }
    }
}
