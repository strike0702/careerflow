package com.careerflow.copilotservice.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolRegistrySchemaSizeTest {

    private static final int LEGACY_BASELINE_BYTES = 11_000;

    @Test
    void compactSchemasStayBelowLegacyBaseline() throws Exception {
        ToolRegistry registry = new ToolRegistry();
        String payload = new ObjectMapper().writeValueAsString(registry.getLlmToolSchemas());
        assertTrue(
            payload.length() < LEGACY_BASELINE_BYTES,
            () -> "Expected compact schemas below " + LEGACY_BASELINE_BYTES + " bytes but was " + payload.length()
        );
    }
}
