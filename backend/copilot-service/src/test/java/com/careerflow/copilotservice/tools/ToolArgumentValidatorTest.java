package com.careerflow.copilotservice.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ToolArgumentValidatorTest {

    private ToolArgumentValidator validator;
    private ToolRegistry registry;

    @BeforeEach
    void setUp() {
        validator = new ToolArgumentValidator(new ObjectMapper());
        registry = new ToolRegistry();
    }

    @Test
    void acceptsValidUpdateStatusArguments() {
        ToolDefinition definition = registry.findByName("update_application_status").orElseThrow();

        assertDoesNotThrow(() -> validator.validate(definition, Map.of(
            "applicationId", "c1f729db-6014-4fb5-9fb9-dcbca9c00424",
            "status", "INTERVIEW"
        )));
    }

    @Test
    void rejectsLowercaseInterviewWithoutNormalization() {
        ToolDefinition definition = registry.findByName("update_application_status").orElseThrow();

        assertThrows(IllegalArgumentException.class, () -> validator.validate(definition, Map.of(
            "applicationId", "c1f729db-6014-4fb5-9fb9-dcbca9c00424",
            "status", "interview"
        )));
    }

    @Test
    void acceptsInterviewAliasAfterNormalization() {
        ToolDefinition definition = registry.findByName("update_application_status").orElseThrow();
        Map<String, Object> normalized = ApplicationStatusNormalizer.normalizeArguments(
            "update_application_status",
            Map.of(
                "applicationId", "c1f729db-6014-4fb5-9fb9-dcbca9c00424",
                "status", "interview"
            )
        );

        assertDoesNotThrow(() -> validator.validate(definition, normalized));
    }

    @Test
    void collectMissingRequiredReturnsMissingPropertyNames() {
        ToolDefinition definition = registry.findByName("update_application_status").orElseThrow();

        List<String> missing = validator.collectMissingRequired(definition, Map.of(
            "applicationId", "c1f729db-6014-4fb5-9fb9-dcbca9c00424"
        ));

        assertEquals(List.of("status"), missing);
    }

    @Test
    void rejectsMissingRequiredField() {
        ToolDefinition definition = registry.findByName("update_application_status").orElseThrow();

        assertThrows(IllegalArgumentException.class, () -> validator.validate(definition, Map.of(
            "applicationId", "c1f729db-6014-4fb5-9fb9-dcbca9c00424"
        )));
    }
}
