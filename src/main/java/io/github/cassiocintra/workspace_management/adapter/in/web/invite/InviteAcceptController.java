package io.github.cassiocintra.workspace_management.adapter.in.web.invite;

import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.adapter.in.web.request.InviteTokenRequest;
import io.github.cassiocintra.workspace_management.adapter.in.web.response.AcceptedInviteResponse;
import io.github.cassiocintra.workspace_management.adapter.in.web.response.InviteInfoResponse;
import io.github.cassiocintra.workspace_management.application.port.in.AcceptInviteUseCase;
import io.github.cassiocintra.workspace_management.application.port.in.InviteUseCase;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/invites")
public class InviteAcceptController {

    private final InviteUseCase inviteUseCase;
    private final AcceptInviteUseCase acceptInviteUseCase;

    public InviteAcceptController(InviteUseCase inviteUseCase, AcceptInviteUseCase acceptInviteUseCase) {
        this.inviteUseCase = inviteUseCase;
        this.acceptInviteUseCase = acceptInviteUseCase;
    }

    @PostMapping("/info")
    public InviteInfoResponse getInviteInfo(@Valid @RequestBody InviteTokenRequest request) {
        log.debug("Fetching invite info");
        return InviteInfoResponse.from(inviteUseCase.getInviteInfo(request.token()));
    }

    @PostMapping("/accept")
    public AcceptedInviteResponse acceptInvite(@Valid @RequestBody InviteTokenRequest request) {
        log.info("Accepting invite [userId={}]", TenantContext.getUserId());
        var workspaceId = acceptInviteUseCase.acceptInvite(new AcceptInviteUseCase.AcceptInviteCommand(request.token()));
        log.info("Invite accepted [userId={}, workspaceId={}]", TenantContext.getUserId(), workspaceId);
        return new AcceptedInviteResponse(workspaceId);
    }
}
