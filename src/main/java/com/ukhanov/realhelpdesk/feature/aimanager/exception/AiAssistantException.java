package com.ukhanov.realhelpdesk.feature.aimanager.exception;

import org.springframework.http.HttpStatus;

import com.ukhanov.realhelpdesk.core.exception.ApiException;

public class AiAssistantException extends ApiException {

    public AiAssistantException(String message, HttpStatus status) {
        super(message, status);
    }

    public AiAssistantException(String message, HttpStatus status, Throwable cause) {
        super(message, status, cause);
    }

    public static AiAssistantException notFound(String message) {
        return new AiAssistantException(message, HttpStatus.NOT_FOUND);
    }

    public static AiAssistantException badRequest(String message) {
        return new AiAssistantException(message, HttpStatus.BAD_REQUEST);
    }

    public static AiAssistantException forbidden(String message) {
        return new AiAssistantException(message, HttpStatus.FORBIDDEN);
    }

    public static AiAssistantException conflict(String message) {
        return new AiAssistantException(message, HttpStatus.CONFLICT);
    }

    public static AiAssistantException preconditionFailed(String message) {
        return new AiAssistantException(message, HttpStatus.PRECONDITION_FAILED);
    }

    public static AiAssistantException providerError(String message) {
        return new AiAssistantException(message, HttpStatus.BAD_GATEWAY);
    }
}
