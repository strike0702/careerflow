package com.careerflow.copilotservice.tools;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApplicationStatusNormalizerTest {

    @Test
    void mapsInterviewAliasToInterview() {
        assertEquals("INTERVIEW", ApplicationStatusNormalizer.normalizeStatus("interview"));
        assertEquals("INTERVIEW", ApplicationStatusNormalizer.normalizeStatus("INTERVIEW"));
        assertEquals("INTERVIEW", ApplicationStatusNormalizer.normalizeStatus("in interview"));
        assertEquals("INTERVIEW", ApplicationStatusNormalizer.normalizeStatus("INTERVIEWING"));
    }

    @Test
    void preservesValidEnumValues() {
        assertEquals("APPLIED", ApplicationStatusNormalizer.normalizeStatus("applied"));
        assertEquals("OFFERED", ApplicationStatusNormalizer.normalizeStatus("OFFERED"));
    }

    @Test
    void normalizesStatusFieldForUpdateTool() {
        Map<String, Object> normalized = ApplicationStatusNormalizer.normalizeArguments(
            "update_application_status",
            Map.of(
                "applicationId", "607a8404-2397-4a7e-a536-2dba505f4fc5",
                "status", "interview"
            )
        );

        assertEquals("INTERVIEW", normalized.get("status"));
    }
}
