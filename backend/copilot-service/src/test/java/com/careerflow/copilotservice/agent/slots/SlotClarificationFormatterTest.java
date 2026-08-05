package com.careerflow.copilotservice.agent.slots;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

class SlotClarificationFormatterTest {

    @Test
    void enumQuestionListsAllOptions() {
        SlotSpec spec = SlotSpec.enumSlot(
            "roundType",
            List.of("PHONE_SCREEN", "TECHNICAL", "SYSTEM_DESIGN", "BEHAVIORAL", "HIRING_MANAGER", "HR", "ONSITE"),
            Map.of(),
            "What type of interview round is this (for example technical, behavioral, or phone screen)?"
        );

        String question = SlotClarificationFormatter.formatQuestion(spec);

        assertTrue(question.contains("Choose one:"));
        assertTrue(question.contains("Phone Screen"));
        assertTrue(question.contains("Technical"));
        assertTrue(question.contains("System Design"));
        assertTrue(question.contains("Behavioral"));
        assertTrue(question.contains("Hiring Manager"));
        assertTrue(question.contains("HR"));
        assertTrue(question.contains("Onsite"));
    }
}
