package com.careerflow.copilotservice.agent;

import com.careerflow.copilotservice.agent.session.ActionSession;
import com.careerflow.copilotservice.agent.slots.SlotCatalog;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Component
public class ClarificationQuestionBuilder {

    private final SlotCatalog slotCatalog;

    public ClarificationQuestionBuilder(SlotCatalog slotCatalog) {
        this.slotCatalog = slotCatalog;
    }

    public String build(String toolName, List<String> missingSlots) {
        Set<String> uniqueSlots = new LinkedHashSet<>(missingSlots);
        List<String> questions = slotCatalog.missingSlotQuestions(toolName, List.copyOf(uniqueSlots));
        if (questions.size() == 1) {
            return "Before I can complete " + humanize(toolName) + ", I need one detail: " + questions.getFirst();
        }
        return "Before I can complete " + humanize(toolName) + ", I still need:\n- "
            + String.join("\n- ", questions);
    }

    public String buildPendingContext(ActionSession session) {
        return """
            Tool: %s
            Known values: %s
            Missing: %s
            Merge the user's latest reply into the pending action and call the same tool when ready.
            """.formatted(
            session.toolName(),
            session.collectedArgs(),
            session.missingSlots()
        ).trim();
    }

    public static String abandonmentMessage(String toolName) {
        return "I still need a few details to " + humanize(toolName)
            + ". You can finish this in the app UI, or start over with all details in one message.";
    }

    private static String humanize(String value) {
        return value.replace('_', ' ');
    }
}

