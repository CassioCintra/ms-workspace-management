package io.github.cassiocintra.workspace_management.domain.exception;

public class ServiceUnavailableException extends RuntimeException {

    private ServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public static ServiceUnavailableException unavailable(String service, Throwable cause) {
        return new ServiceUnavailableException("Service unavailable: " + service, cause);
    }
}
