package com.careerflow.copilotservice.shared.guardrails;

public class GuardrailStoreUnavailableException extends RuntimeException {

    public GuardrailStoreUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
