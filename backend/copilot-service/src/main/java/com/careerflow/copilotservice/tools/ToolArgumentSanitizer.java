package com.careerflow.copilotservice.tools;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ToolArgumentSanitizer {

    private ToolArgumentSanitizer() {
    }

    public static Map<String, Object> stripNullAndBlank(Map<String, Object> arguments) {
        if (arguments == null || arguments.isEmpty()) {
            return Map.of();
        }

        Map<String, Object> sanitized = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : arguments.entrySet()) {
            Object value = entry.getValue();
            if (value == null) {
                continue;
            }
            if (value instanceof String stringValue && stringValue.isBlank()) {
                continue;
            }
            sanitized.put(entry.getKey(), value);
        }
        return Map.copyOf(sanitized);
    }
}
