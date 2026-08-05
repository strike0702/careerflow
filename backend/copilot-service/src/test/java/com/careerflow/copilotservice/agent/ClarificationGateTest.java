package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.tools.ToolArgumentValidator;
import com.careerflow.copilotservice.tools.ToolDefinition;
import com.careerflow.copilotservice.tools.ToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClarificationGateTest {

    private ClarificationGate clarificationGate;
    private ToolDefinition scheduleInterview;

    @BeforeEach
    void setUp() {
        CopilotAgentTestFixtures.TemporalStack stack = CopilotAgentTestFixtures.temporalStack();
        clarificationGate = stack.clarificationGate();
        scheduleInterview = stack.toolRegistry().findByName("schedule_interview").orElseThrow();
    }

    @Test
    void detectsMissingRequiredFields() {
        ClarificationGate.ClarificationResult result = clarificationGate.evaluate(
            "schedule_interview",
            scheduleInterview,
            Map.of("applicationId", "607a8404-2397-4a7e-a536-2dba505f4fc5"),
            ZoneId.of("Asia/Kolkata")
        );

        assertTrue(result.needsClarification());
        assertTrue(result.missingSlots().contains("roundType"));
        assertTrue(result.missingSlots().contains("mode"));
        assertTrue(result.missingSlots().contains("scheduledDate"));
        assertTrue(result.missingSlots().contains("scheduledTime"));
    }

    @Test
    void detectsMissingTimeWhenDateOnlyProvided() {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("applicationId", "607a8404-2397-4a7e-a536-2dba505f4fc5");
        args.put("roundType", "TECHNICAL");
        args.put("mode", "REMOTE");
        args.put("scheduledDate", "2026-08-08");

        ClarificationGate.ClarificationResult result = clarificationGate.evaluate(
            "schedule_interview",
            scheduleInterview,
            args,
            ZoneId.of("Asia/Kolkata")
        );

        assertTrue(result.needsClarification());
        assertTrue(result.missingSlots().contains("scheduledTime"));
        assertFalse(result.missingSlots().contains("scheduledDate"));
    }

    @Test
    void acceptsCompleteScheduleInterviewArgs() {
        ClarificationGate.ClarificationResult result = clarificationGate.evaluate(
            "schedule_interview",
            scheduleInterview,
            Map.of(
                "applicationId", "607a8404-2397-4a7e-a536-2dba505f4fc5",
                "roundType", "TECHNICAL",
                "mode", "REMOTE",
                "scheduledDate", "2026-08-08",
                "scheduledTime", "14:00:00"
            ),
            ZoneId.of("Asia/Kolkata")
        );

        assertFalse(result.needsClarification());
    }

    @Test
    void mergesPartialArgsDeterministically() {
        Map<String, Object> merged = clarificationGate.mergeArgs(
            Map.of("applicationId", "607a8404-2397-4a7e-a536-2dba505f4fc5", "roundType", "TECHNICAL"),
            Map.of("mode", "REMOTE", "scheduledDate", "2026-08-08", "scheduledTime", "15:00:00")
        );

        assertTrue(merged.containsKey("applicationId"));
        assertTrue(merged.containsKey("roundType"));
        assertTrue(merged.containsKey("mode"));
        assertTrue(merged.containsKey("scheduledDate"));
        assertTrue(merged.containsKey("scheduledTime"));
    }
}
