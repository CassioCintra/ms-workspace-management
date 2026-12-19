package io.github.cassiocintra.workspace_management.adapter.out.messaging;

sealed interface InviteEvent permits UserInvitedEvent, InviteRevokedEvent {
}
