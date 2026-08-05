package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.tools.ToolArgumentSanitizer;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Map;

public final class ToolCallParser {

    private ToolCallParser() {
    }

    public static Map<String, Object> parseArguments(ObjectMapper objectMapper, String argumentsJson) {
        if (argumentsJson == null || argumentsJson.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(argumentsJson, new TypeReference<>() {});
            return ToolArgumentSanitizer.stripNullAndBlank(parsed);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Tool arguments must be valid JSON");
        }
    }
}
