package io.github.cassiocintra.workspace_management.adapter.in.web.filter;

import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;
import java.util.Optional;
import io.github.cassiocintra.workspace_management.application.TenantContext;
import io.github.cassiocintra.workspace_management.application.port.in.CheckWorkspaceMembershipUseCase;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

@Slf4j
@Component
public class WorkspaceMembershipFilter extends OncePerRequestFilter {

    private static final String WORKSPACE_ID_CLAIM = "workspace_id";
    private static final RequestMatcher WORKSPACE_ROUTES =
            PathPatternRequestMatcher.withDefaults().matcher("/workspaces/{id}/**");

    private final CheckWorkspaceMembershipUseCase checkMembership;

    public WorkspaceMembershipFilter(CheckWorkspaceMembershipUseCase checkMembership) {
        this.checkMembership = checkMembership;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        RequestMatcher.MatchResult route = WORKSPACE_ROUTES.matcher(request);

        if (route.isMatch()) {
            Optional<UUID> requestedWorkspace = parseWorkspaceId(route.getVariables().get("id"));
            if (requestedWorkspace.isEmpty()) {
                response.sendError(HttpStatus.BAD_REQUEST.value(), "Invalid workspace id");
                return;
            }
            UUID workspaceId = requestedWorkspace.get();
            if (isTokenOfAnotherWorkspace(workspaceId)) {
                log.warn("Token issued for another workspace [workspaceId={}]", workspaceId);
                response.sendError(HttpStatus.FORBIDDEN.value(), "Token issued for another workspace");
                return;
            }
            String userId = TenantContext.getUserId();
            if (userId == null) {
                Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                if (auth != null) userId = auth.getName();
            }

            Optional<WorkspaceRole> role = userId == null
                    ? Optional.empty()
                    : checkMembership.findRole(workspaceId, userId);
            if (role.isEmpty()) {
                log.warn("Membership check failed [workspaceId={}, userId={}]", workspaceId, userId);
                response.sendError(HttpStatus.FORBIDDEN.value(), "Not a member of this workspace");
                return;
            }

            TenantContext.setWorkspaceId(workspaceId.toString());
            TenantContext.setWorkspaceRole(role.get());
            grantRole(role.get());
        }

        filterChain.doFilter(request, response);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String method = request.getMethod();
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return HttpMethod.POST.matches(method) && "/workspaces".equals(path);
    }

    private static Optional<UUID> parseWorkspaceId(String value) {
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private static boolean isTokenOfAnotherWorkspace(UUID workspaceId) {
        return SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt
                && jwt.getToken().hasClaim(WORKSPACE_ID_CLAIM)
                && !workspaceId.toString().equals(jwt.getToken().getClaimAsString(WORKSPACE_ID_CLAIM));
    }

    private void grantRole(WorkspaceRole role) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication().toBuilder()
                .authorities(authorities -> authorities.add(new SimpleGrantedAuthority("ROLE_" + role.name())))
                .build();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
    }
}
