package io.github.cassiocintra.workspace_management.adapter.in.web;

import org.springframework.security.access.AccessDeniedException;
import io.github.cassiocintra.workspace_management.domain.exception.ApplicationNameAlreadyExistsException;
import io.github.cassiocintra.workspace_management.domain.exception.ApplicationNotFoundException;
import io.github.cassiocintra.workspace_management.domain.exception.ServiceUnavailableException;
import io.github.cassiocintra.workspace_management.domain.exception.LastAdminException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteNotPendingException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteNotFoundException;
import io.github.cassiocintra.workspace_management.adapter.in.web.response.ErrorResponse;
import io.github.cassiocintra.workspace_management.domain.exception.InviteEmailMismatchException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteExpiredException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteTokenNotFoundException;
import io.github.cassiocintra.workspace_management.domain.exception.InviteAlreadyPendingException;
import io.github.cassiocintra.workspace_management.domain.exception.MemberNotFoundException;
import io.github.cassiocintra.workspace_management.domain.exception.WorkspaceNotFoundException;
import io.github.cassiocintra.workspace_management.domain.exception.WorkspaceSlugAlreadyExistsException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(InviteTokenNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleInviteTokenNotFound(InviteTokenNotFoundException ex, HttpServletRequest request) {
        log.warn("Invite token not found [uri={}, message={}]", LoggableUri.of(request), ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.of(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(InviteNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleInviteNotFound(InviteNotFoundException ex, HttpServletRequest request) {
        log.warn("Invite not found [uri={}, message={}]", LoggableUri.of(request), ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.of(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(InviteNotPendingException.class)
    public ResponseEntity<ErrorResponse> handleInviteNotPending(InviteNotPendingException ex, HttpServletRequest request) {
        log.warn("Invite not pending [uri={}, message={}]", LoggableUri.of(request), ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(ErrorResponse.of(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(InviteExpiredException.class)
    public ResponseEntity<ErrorResponse> handleInviteExpired(InviteExpiredException ex, HttpServletRequest request) {
        log.warn("Invite expired [uri={}, message={}]", LoggableUri.of(request), ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.GONE)
                .body(ErrorResponse.of(HttpStatus.GONE, ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(InviteEmailMismatchException.class)
    public ResponseEntity<ErrorResponse> handleInviteEmailMismatch(InviteEmailMismatchException ex, HttpServletRequest request) {
        log.warn("Invite email mismatch [uri={}]", LoggableUri.of(request));
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(ErrorResponse.of(HttpStatus.FORBIDDEN, ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(InviteAlreadyPendingException.class)
    public ResponseEntity<ErrorResponse> handleInviteConflict(InviteAlreadyPendingException ex, HttpServletRequest request) {
        log.warn("Invite conflict [uri={}, message={}]", LoggableUri.of(request), ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(ErrorResponse.of(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(MemberNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleMemberNotFound(MemberNotFoundException ex, HttpServletRequest request) {
        log.warn("Member not found [uri={}, message={}]", LoggableUri.of(request), ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.of(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(LastAdminException.class)
    public ResponseEntity<ErrorResponse> handleLastAdmin(LastAdminException ex, HttpServletRequest request) {
        log.warn("Workspace would lose its last admin [uri={}, message={}]", LoggableUri.of(request), ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(ErrorResponse.of(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(ApplicationNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleApplicationNotFound(ApplicationNotFoundException ex, HttpServletRequest request) {
        log.warn("Application not found [uri={}, message={}]", LoggableUri.of(request), ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.of(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(ApplicationNameAlreadyExistsException.class)
    public ResponseEntity<ErrorResponse> handleApplicationNameConflict(ApplicationNameAlreadyExistsException ex, HttpServletRequest request) {
        log.warn("Application name conflict [uri={}, message={}]", LoggableUri.of(request), ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(ErrorResponse.of(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(ServiceUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleServiceUnavailable(ServiceUnavailableException ex, HttpServletRequest request) {
        log.error("Service unavailable [uri={}, message={}]", LoggableUri.of(request), ex.getMessage(), ex);
        return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ErrorResponse.of(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        log.warn("Access denied [uri={}, message={}]", LoggableUri.of(request), ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(ErrorResponse.of(HttpStatus.FORBIDDEN, ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(WorkspaceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(WorkspaceNotFoundException ex, HttpServletRequest request) {
        log.warn("Workspace not found [uri={}, message={}]", LoggableUri.of(request), ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.of(HttpStatus.NOT_FOUND, ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler(WorkspaceSlugAlreadyExistsException.class)
    public ResponseEntity<ErrorResponse> handleSlugConflict(WorkspaceSlugAlreadyExistsException ex, HttpServletRequest request) {
        log.warn("Workspace slug conflict [uri={}, message={}]", LoggableUri.of(request), ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(ErrorResponse.of(HttpStatus.CONFLICT, ex.getMessage(), request.getRequestURI()));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, TypeMismatchException.class})
    public ResponseEntity<ErrorResponse> handleMalformedRequest(Exception ex, HttpServletRequest request) {
        log.warn("Malformed request [uri={}, message={}]", LoggableUri.of(request), ex.getMessage());
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(HttpStatus.BAD_REQUEST, "The request body or parameters are malformed.", request.getRequestURI()));
    }

    @ExceptionHandler(Throwable.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Throwable ex, HttpServletRequest request) {
        if (ex instanceof org.springframework.web.ErrorResponse error && error.getStatusCode().is4xxClientError()) {
            var status = HttpStatus.valueOf(error.getStatusCode().value());
            log.warn("Request rejected [uri={}, status={}]", LoggableUri.of(request), status.value());
            return ResponseEntity
                    .status(status)
                    .body(ErrorResponse.of(status, error.getBody().getDetail(), request.getRequestURI()));
        }
        log.error("Unexpected error [uri={}]", LoggableUri.of(request), ex);
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponse.of(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.", request.getRequestURI()));
    }
}
