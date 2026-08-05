package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.agent.slots.SlotCatalog;
import com.careerflow.copilotservice.agent.temporal.TemporalArgumentComposer;
import com.careerflow.copilotservice.agent.temporal.TemporalArgumentDecomposer;
import com.careerflow.copilotservice.agent.temporal.TemporalSanityGuard;
import com.careerflow.copilotservice.tools.ToolArgumentValidator;
import com.careerflow.copilotservice.tools.ToolRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Clock;

public final class CopilotAgentTestFixtures {

    private CopilotAgentTestFixtures() {
    }

    public record TemporalStack(
        ToolRegistry toolRegistry,
        SlotCatalog slotCatalog,
        TemporalArgumentDecomposer decomposer,
        TemporalArgumentComposer composer,
        ClarificationGate clarificationGate
    ) {
    }

    public static TemporalStack temporalStack() {
        return temporalStack(Clock.systemUTC());
    }

    public static TemporalStack temporalStack(Clock clock) {
        ToolRegistry toolRegistry = new ToolRegistry();
        SlotCatalog slotCatalog = new SlotCatalog(toolRegistry);
        TemporalSanityGuard sanityGuard = new TemporalSanityGuard(clock);
        TemporalArgumentComposer composer = new TemporalArgumentComposer(slotCatalog, sanityGuard);
        TemporalArgumentDecomposer decomposer = new TemporalArgumentDecomposer(slotCatalog);
        ClarificationGate clarificationGate = new ClarificationGate(
            new ToolArgumentValidator(new ObjectMapper()),
            slotCatalog,
            composer
        );
        return new TemporalStack(toolRegistry, slotCatalog, decomposer, composer, clarificationGate);
    }
}
