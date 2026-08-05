package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.llm.LlmMessage;
import com.careerflow.copilotservice.tools.ToolRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SynthesisFallbackMessagesTest {

    private final ToolRegistry toolRegistry = new ToolRegistry();

    @Test
    void returnsWriteMessageWhenMutatingToolRanThisTurn() {
        List<LlmMessage> history = List.of(
            new LlmMessage("user", "update snapmint to interviewing", null, null),
            new LlmMessage("tool", "{\"status\":\"ok\"}", "call-1", "update_application_status")
        );

        assertEquals(
            SynthesisFallbackMessages.AFTER_WRITE,
            SynthesisFallbackMessages.forHistory(history, toolRegistry)
        );
    }

    @Test
    void returnsReadMessageWhenOnlyReadToolsRanThisTurn() {
        List<LlmMessage> history = List.of(
            new LlmMessage("user", "show snapmint applications", null, null),
            new LlmMessage("tool", "{\"content\":[]}", "call-1", "search_applications")
        );

        assertEquals(
            SynthesisFallbackMessages.AFTER_READ,
            SynthesisFallbackMessages.forHistory(history, toolRegistry)
        );
    }

    @Test
    void returnsGenericMessageWhenNoToolsRanThisTurn() {
        List<LlmMessage> history = List.of(
            new LlmMessage("user", "hello", null, null)
        );

        assertEquals(
            SynthesisFallbackMessages.NO_TOOLS,
            SynthesisFallbackMessages.forHistory(history, toolRegistry)
        );
    }

    @Test
    void ignoresToolMessagesFromPriorTurns() {
        List<LlmMessage> history = List.of(
            new LlmMessage("user", "search snapmint", null, null),
            new LlmMessage("tool", "{\"content\":[]}", "call-old", "search_applications"),
            new LlmMessage("assistant", "Found one application.", null, null),
            new LlmMessage("user", "thanks", null, null)
        );

        assertEquals(
            SynthesisFallbackMessages.NO_TOOLS,
            SynthesisFallbackMessages.forHistory(history, toolRegistry)
        );
    }
}
