package io.github.cassiocintra.workspace_management.adapter.in.web.security;

import org.springframework.security.access.prepost.PreAuthorize;
import io.github.cassiocintra.workspace_management.domain.workspace.WorkspaceRole;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Requires this role, or a higher one, in the workspace of the request path. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasRole('{value}')")
public @interface MinimumRole {

    WorkspaceRole value();
}
