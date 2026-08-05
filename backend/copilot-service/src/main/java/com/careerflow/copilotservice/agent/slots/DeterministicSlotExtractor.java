package com.careerflow.copilotservice.agent.slots;

import java.util.Map;
import java.util.Optional;

public interface DeterministicSlotExtractor {

    Optional<Map<String, Object>> extract(String userMessage, ExtractionContext context);

    record ExtractionContext(
        String toolName,
        java.util.List<String> missingSlots,
        Map<String, Object> collectedArgs
    ) {}
}
