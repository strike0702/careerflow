package com.careerflow.copilotservice.tools;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ToolArgumentSanitizerTest {

    @Test
    void stripsNullAndBlankOptionalFields() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("company", "Groww");
        input.put("status", null);
        input.put("notes", "  ");

        Map<String, Object> sanitized = ToolArgumentSanitizer.stripNullAndBlank(input);

        assertEquals("Groww", sanitized.get("company"));
        assertFalse(sanitized.containsKey("status"));
        assertFalse(sanitized.containsKey("notes"));
    }
}
