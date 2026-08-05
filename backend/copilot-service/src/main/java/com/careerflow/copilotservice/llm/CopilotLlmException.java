package com.careerflow.copilotservice.llm;

public class CopilotLlmException extends RuntimeException {

    public enum Category {
        PROVIDER_RATE_LIMIT,
        PROVIDER_AUTH,
        TOOL_VALIDATION,
        CIRCUIT_OPEN,
        NETWORK,
        CONFIG,
        UNKNOWN
    }

    private final String userMessage;
    private final Category category;

    public CopilotLlmException(String userMessage, Category category, Throwable cause) {
        super(userMessage, cause);
        this.userMessage = userMessage;
        this.category = category;
    }

    public String userMessage() {
        return userMessage;
    }

    public Category category() {
        return category;
    }

    /** Expected user-facing failures that should not produce error-level stack traces. */
    public static boolean isOperationalFailure(Category category) {
        return category == Category.PROVIDER_RATE_LIMIT || category == Category.CIRCUIT_OPEN;
    }
}
