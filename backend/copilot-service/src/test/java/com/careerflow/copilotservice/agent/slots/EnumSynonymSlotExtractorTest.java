package com.careerflow.copilotservice.agent.slots;

import com.careerflow.copilotservice.tools.ToolRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnumSynonymSlotExtractorTest {

    private EnumSynonymSlotExtractor extractor;

    @BeforeEach
    void setUp() {
        extractor = new EnumSynonymSlotExtractor(new SlotCatalog(new ToolRegistry()));
    }

    @Test
    void fillsTechnicalAndRemoteFromNaturalLanguage() {
        var result = extractor.extract(
            "it's a technical round and the mode is remote",
            new DeterministicSlotExtractor.ExtractionContext(
                "schedule_interview",
                List.of("roundType", "mode"),
                Map.of("applicationId", "aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78")
            )
        );

        assertTrue(result.isPresent());
        assertEquals("TECHNICAL", result.get().get("roundType"));
        assertEquals("REMOTE", result.get().get("mode"));
    }
}
