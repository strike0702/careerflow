package com.careerflow.copilotservice.agent.slots;

import com.careerflow.copilotservice.llm.LlmCompletionRequest;
import com.careerflow.copilotservice.llm.LlmCompletionResult;
import com.careerflow.copilotservice.llm.LlmMessage;
import com.careerflow.copilotservice.llm.LlmProvider;
import com.careerflow.copilotservice.llm.LlmToolCall;
import com.careerflow.copilotservice.tools.ToolArgumentSanitizer;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class StructuredSlotExtractor {

    private static final String TOOL_NAME = "provide_missing_fields";

    private final LlmProvider llmProvider;
    private final SlotCatalog slotCatalog;
    private final ObjectMapper objectMapper;

    public StructuredSlotExtractor(LlmProvider llmProvider, SlotCatalog slotCatalog, ObjectMapper objectMapper) {
        this.llmProvider = llmProvider;
        this.slotCatalog = slotCatalog;
        this.objectMapper = objectMapper;
    }

    public Optional<Map<String, Object>> extract(
        String systemPrompt,
        List<LlmMessage> history,
        String toolName,
        List<String> missingSlots
    ) {
        Map<String, Object> schema = buildSchema(toolName, missingSlots);
        LlmCompletionRequest request = new LlmCompletionRequest(
            systemPrompt,
            history,
            List.of(schema),
            TOOL_NAME
        );
        LlmCompletionResult result = llmProvider.complete(request);
        if (result == null) {
            return Optional.empty();
        }
        for (LlmToolCall call : result.toolCalls()) {
            if (TOOL_NAME.equals(call.name())) {
                return parseArguments(call.argumentsJson());
            }
        }
        return Optional.empty();
    }

    private Optional<Map<String, Object>> parseArguments(String argumentsJson) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> args = objectMapper.readValue(argumentsJson, Map.class);
            return Optional.of(ToolArgumentSanitizer.stripNullAndBlank(args));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private Map<String, Object> buildSchema(String toolName, List<String> missingSlots) {
        Map<String, Map<String, Object>> properties = new LinkedHashMap<>();
        for (String slot : missingSlots) {
            slotCatalog.findSpec(toolName, slot).ifPresentOrElse(
                spec -> properties.put(spec.name(), propertyFor(spec)),
                () -> properties.put(slot, Map.of("type", "string", "description", slot))
            );
        }
        Map<String, Object> inputSchema = new LinkedHashMap<>();
        inputSchema.put("type", "object");
        inputSchema.put("properties", properties);
        if (!missingSlots.isEmpty()) {
            inputSchema.put("required", missingSlots);
        }
        return Map.of(
            "name", TOOL_NAME,
            "description", "Extract missing fields from the user's latest reply.",
            "inputSchema", inputSchema
        );
    }

    private Map<String, Object> propertyFor(SlotSpec spec) {
        return switch (spec.kind()) {
            case ENUM -> Map.of("type", "string", "enum", spec.enumValues(), "description", spec.question());
            case INTEGER -> Map.of("type", "integer", "description", spec.question());
            case MONEY -> Map.of("type", "number", "description", spec.question());
            case TIME -> Map.of("type", "string", "description", spec.question() + " Use HH:mm:ss.");
            default -> Map.of("type", "string", "description", spec.question());
        };
    }
}
