package com.careerflow.copilotservice.agent.slots;

import com.careerflow.copilotservice.agent.CopilotAgentTestFixtures;
import com.careerflow.copilotservice.agent.ClarificationGate;
import com.careerflow.copilotservice.agent.CopilotTurnScope;
import com.careerflow.copilotservice.agent.session.ActionSession;
import com.careerflow.copilotservice.agent.session.InMemoryActionSessionStore;
import com.careerflow.copilotservice.llm.LlmProvider;
import com.careerflow.copilotservice.tools.ToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SlotExtractionLadderTest {

    @Mock
    private LlmProvider llmProvider;

    private SlotExtractionLadder ladder;
    private ClarificationGate clarificationGate;
    private ToolRegistry toolRegistry;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper();
        CopilotAgentTestFixtures.TemporalStack stack = CopilotAgentTestFixtures.temporalStack();
        toolRegistry = stack.toolRegistry();
        clarificationGate = stack.clarificationGate();
        SlotCatalog slotCatalog = stack.slotCatalog();
        ladder = new SlotExtractionLadder(
            new TimeOfDaySlotExtractor(slotCatalog),
            new RelativeDateSlotExtractor(slotCatalog),
            new EnumSynonymSlotExtractor(slotCatalog),
            llmProvider,
            new StructuredSlotExtractor(llmProvider, slotCatalog, objectMapper),
            toolRegistry,
            slotCatalog,
            clarificationGate,
            objectMapper,
            new SimpleMeterRegistry()
        );
        when(llmProvider.complete(any())).thenReturn(null);
    }

    @AfterEach
    void tearDown() {
        CopilotTurnScope.end();
    }

    @Test
    void fillsEnumSlotsWithoutLlm() {
        CopilotTurnScope.begin("Asia/Kolkata");
        ActionSession session = InMemoryActionSessionStore.withDefaultTtl(
            "schedule_interview",
            Map.of(
                "applicationId", "aeb5bda1-0fd5-46cb-a62a-a1eb8af3fb78",
                "scheduledDate", "2026-08-09",
                "scheduledTime", "07:00:00"
            ),
            List.of("roundType", "mode"),
            List.of(),
            1,
            null,
            "write_call",
            UUID.randomUUID()
        );

        Map<String, Object> filled = ladder.fillFromUserMessage(
            session,
            "it's a technical round and the mode is remote",
            "system",
            List.of(),
            List.of()
        );

        assertFalse(clarificationGate.evaluate(
            "schedule_interview",
            toolRegistry.findByName("schedule_interview").orElseThrow(),
            filled,
            CopilotTurnScope.userZone()
        ).needsClarification());
    }
}
