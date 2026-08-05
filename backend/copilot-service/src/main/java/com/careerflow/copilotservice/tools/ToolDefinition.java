package com.careerflow.copilotservice.tools;

import java.util.List;
import java.util.Map;

public record ToolDefinition(
    String name,
    String description,
    Map<String, Object> parametersSchema,
    boolean readOnly,
    boolean requiresConfirmation,
    List<String> llmRequired
) {
    public ToolDefinition(
        String name,
        String description,
        Map<String, Object> parametersSchema,
        boolean readOnly,
        boolean requiresConfirmation
    ) {
        this(name, description, parametersSchema, readOnly, requiresConfirmation, null);
    }

    public ToolDefinition {
        if (llmRequired != null) {
            llmRequired = List.copyOf(llmRequired);
        }
    }

    /**
     * Required fields exposed to the LLM. When {@code llmRequired} is null, inherits from {@code parametersSchema}.
     */
    public List<String> effectiveLlmRequired() {
        if (llmRequired != null) {
            return llmRequired;
        }
        Object required = parametersSchema.get("required");
        if (required instanceof List<?> requiredList) {
            return requiredList.stream().map(String::valueOf).toList();
        }
        return List.of();
    }
}
