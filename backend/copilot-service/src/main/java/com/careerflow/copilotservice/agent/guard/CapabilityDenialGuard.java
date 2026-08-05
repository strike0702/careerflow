package com.careerflow.copilotservice.agent.guard;

import com.careerflow.copilotservice.shared.constants.CopilotToolNames;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.regex.Pattern;

@Component
public class CapabilityDenialGuard {

    private static final Pattern DENIAL = Pattern.compile(
        "\\b(don't have the ability|do not have the ability|cannot create|can't create|"
            + "cannot modify|can't modify|not available|unable to create|unable to modify|"
            + "don't have access|do not have access)\\b",
        Pattern.CASE_INSENSITIVE
    );

    public boolean isCapabilityDenial(String content) {
        if (content == null || content.isBlank()) {
            return false;
        }
        return DENIAL.matcher(content).find();
    }

    public boolean recentIntentSupportsWrite(String recentContext) {
        if (recentContext == null || recentContext.isBlank()) {
            return false;
        }
        String normalized = recentContext.toLowerCase(Locale.ROOT);
        return normalized.contains("schedule")
            || normalized.contains("interview")
            || normalized.contains("offer")
            || normalized.contains("application")
            || normalized.contains("status")
            || normalized.contains("resume")
            || normalized.contains("create")
            || normalized.contains("update");
    }

    public String inferWriteTool(String recentContext) {
        String normalized = recentContext == null ? "" : recentContext.toLowerCase(Locale.ROOT);
        if (normalized.contains("schedule") && normalized.contains("interview")) {
            return CopilotToolNames.SCHEDULE_INTERVIEW;
        }
        if (normalized.contains("offer")) {
            return CopilotToolNames.UPSERT_OFFER;
        }
        if (normalized.contains("status")) {
            return CopilotToolNames.UPDATE_APPLICATION_STATUS;
        }
        if (normalized.contains("resume")) {
            return CopilotToolNames.UPDATE_RESUME;
        }
        return CopilotToolNames.SCHEDULE_INTERVIEW;
    }
}
