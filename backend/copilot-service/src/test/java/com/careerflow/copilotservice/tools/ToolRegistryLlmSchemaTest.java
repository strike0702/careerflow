package com.careerflow.copilotservice.tools;

import com.careerflow.copilotservice.shared.constants.CopilotToolNames;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolRegistryLlmSchemaTest {

    @Test
    void scheduleInterviewLlmSchemaHasNoRequiredFields() {
        ToolRegistry registry = new ToolRegistry();
        Map<String, Object> schema = registry.getLlmToolSchemas(List.of(CopilotToolNames.SCHEDULE_INTERVIEW)).getFirst();
        @SuppressWarnings("unchecked")
        Map<String, Object> inputSchema = (Map<String, Object>) schema.get("inputSchema");

        assertFalse(inputSchema.containsKey("required"));
    }

    @Test
    void resolverToolsDoNotExposePaginationToLlm() {
        ToolRegistry registry = new ToolRegistry();

        assertFalse(hasProperty(registry, CopilotToolNames.SEARCH_APPLICATIONS, "page"));
        assertFalse(hasProperty(registry, CopilotToolNames.SEARCH_APPLICATIONS, "size"));
        assertFalse(hasProperty(registry, CopilotToolNames.LIST_INTERVIEWS, "page"));
        assertFalse(hasProperty(registry, CopilotToolNames.LIST_INTERVIEWS, "size"));
    }

    @Test
    void scheduleInterviewExecutorSchemaStillRequiresBusinessFields() {
        ToolRegistry registry = new ToolRegistry();
        ToolDefinition definition = registry.findByName(CopilotToolNames.SCHEDULE_INTERVIEW).orElseThrow();
        @SuppressWarnings("unchecked")
        List<String> required = (List<String>) definition.parametersSchema().get("required");

        assertTrue(required.containsAll(List.of("applicationId", "roundType", "mode", "scheduledAt")));
    }

    private static boolean hasProperty(ToolRegistry registry, String toolName, String propertyName) {
        Map<String, Object> schema = registry.getLlmToolSchemas(List.of(toolName)).getFirst();
        @SuppressWarnings("unchecked")
        Map<String, Object> inputSchema = (Map<String, Object>) schema.get("inputSchema");
        @SuppressWarnings("unchecked")
        Map<String, Object> properties = (Map<String, Object>) inputSchema.get("properties");
        return properties.containsKey(propertyName);
    }
}
