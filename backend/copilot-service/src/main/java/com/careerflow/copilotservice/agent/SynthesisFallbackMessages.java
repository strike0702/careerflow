package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.llm.LlmMessage;
import com.careerflow.copilotservice.tools.ToolRegistry;

import java.util.List;

final class SynthesisFallbackMessages {

    static final String AFTER_WRITE =
        "I've completed the requested change, but I'm experiencing high traffic and couldn't generate a full summary. Your data is already updated.";
    static final String AFTER_READ =
        "I've gathered the information you requested, but I'm experiencing high traffic and couldn't generate a full summary.";
    static final String NO_TOOLS =
        "I'm experiencing high traffic and couldn't finish my response. Please try again in a moment.";

    private SynthesisFallbackMessages() {
    }

    static String forHistory(List<LlmMessage> history, ToolRegistry toolRegistry) {
        List<LlmMessage> currentTurn = messagesSinceLastUser(history);

        boolean anyTool = false;
        boolean anyWrite = false;

        for (LlmMessage message : currentTurn) {
            if (!"tool".equals(message.role())) {
                continue;
            }
            anyTool = true;
            if (message.toolName() != null
                && toolRegistry.findByName(message.toolName())
                    .map(definition -> !definition.readOnly())
                    .orElse(false)) {
                anyWrite = true;
                break;
            }
        }

        if (anyWrite) {
            return AFTER_WRITE;
        }
        if (anyTool) {
            return AFTER_READ;
        }
        return NO_TOOLS;
    }

    private static List<LlmMessage> messagesSinceLastUser(List<LlmMessage> history) {
        int lastUserIndex = -1;
        for (int index = history.size() - 1; index >= 0; index--) {
            if ("user".equals(history.get(index).role())) {
                lastUserIndex = index;
                break;
            }
        }
        if (lastUserIndex < 0) {
            return List.of();
        }
        return history.subList(lastUserIndex + 1, history.size());
    }
}
